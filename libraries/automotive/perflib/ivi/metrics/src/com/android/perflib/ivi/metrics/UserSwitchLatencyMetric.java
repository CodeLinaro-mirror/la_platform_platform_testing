/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.perflib.ivi.metrics;

import com.android.perflib.core.metrics.Kpi;
import com.android.perflib.core.metrics.Metric;
import com.android.perflib.core.metrics.MetricConfig;
import com.android.perflib.ivi.helpers.PerfettoHelper;
import com.android.perflib.ivi.helpers.TraceProcessorHelper;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.Option;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.ByteArrayInputStreamSource;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.proto.TestRecordProto.FailureStatus;
import com.android.tradefed.result.FileInputStreamSource;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.util.StreamUtil;
import java.util.NoSuchElementException;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Metric for measuring the user switch latency on IVI devices. */
public class UserSwitchLatencyMetric implements Metric {
    private static final String KPI_NAME = "UserSwitchLatency";
    private static final String ANDROID_AUTO_MULTIUSER = "android_auto_multiuser";
    private static final String USER_SWITCH = "user_switch";
    private static final String DURATION_MS = "duration_ms";

    private static final String CONFIG_RESOURCE_PATH =
            "/perfetto/user_switch_perfetto_config.textproto";
    private static final String CONFIG_PATH_ON_DEVICE =
            "/data/misc/perfetto-traces/user_switch_perfetto_config.textproto";

    @Option(
            name = "user-switch-median-latency-threshold",
            description =
                    "Threshold for median user switch latency in milliseconds. If the median"
                        + " latency across all iterations exceeds this threshold, the KPI fails.")
    protected double mThreshold = 2200.0;

    @Option(
            name = "expected-start-event",
            description =
                    "Expected prefix for the start_event in the Perfetto metric output. User switch"
                        + " events that do not start with this string are skipped. Leave empty to"
                        + " match any start event.")
    private String mExpectedStartEvent = "UserController.startUser";

    @Option(
            name = "expected-end-event",
            description =
                    "Expected exact name for the end_event in the Perfetto metric output. User"
                            + " switch events that do not exactly match this string are skipped.")
    private String mExpectedEndEvent = "com.android.car.carlauncher";

    @Option(
            name = "host-trace-output-dir",
            description =
                    "Host directory to save Perfetto traces. If unspecified, a temporary staging"
                            + " directory is created and automatically deleted during cleanup.")
    private File mHostTraceOutputDir;

    private ITestDevice mDevice;
    private TraceProcessorHelper mTraceProcessor;
    private final PerfettoHelper mPerfettoHelper = new PerfettoHelper();

    private int mIteration;
    private String mCurrentPid;
    private boolean mIsGeneratedTraceDir = false;

    private final List<File> mTraceFiles = new ArrayList<>();
    private final List<String> mUserSwitchEventsJson = new ArrayList<>();

    @Override
    public void init(ITestDevice device, MetricConfig metricConfig) throws ConfigurationException {
        if (mExpectedStartEvent.trim().isEmpty() || mExpectedEndEvent.trim().isEmpty()) {
            throw new ConfigurationException(
                    "Both expected-start-event and expected-end-event must be non-empty.");
        }

        mDevice = device;
        try {
            mTraceProcessor = new TraceProcessorHelper(metricConfig.getBuildInfo());
        } catch (FileNotFoundException e) {
            throw new ConfigurationException(
                    "trace_processor_shell dependency missing from build info", e);
        }

        try {
            String configContent = loadConfig(CONFIG_RESOURCE_PATH);
            pushConfig(device, configContent, CONFIG_PATH_ON_DEVICE);
        } catch (DeviceNotAvailableException | IOException e) {
            throw new RuntimeException(
                    "Failed to push Perfetto config to device: " + CONFIG_PATH_ON_DEVICE, e);
        }

        if (mHostTraceOutputDir == null) {
            try {
                mHostTraceOutputDir = Files.createTempDirectory("perfetto_traces_").toFile();
                mIsGeneratedTraceDir = true;
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    @Override
    public void startSession() {
        try {
            mCurrentPid = mPerfettoHelper.startTracing(mDevice, CONFIG_PATH_ON_DEVICE, mIteration);
        } catch (DeviceNotAvailableException e) {
            throw new RuntimeException("Failed to start Perfetto tracing session", e);
        }
    }

    @Override
    public void stopSession() {
        if (mCurrentPid == null) {
            CLog.w("stopSession called without an active Perfetto tracing session.");
            mIteration++;
            return;
        }

        try {
            File traceFile =
                    mPerfettoHelper.stopAndPullTrace(
                            mDevice, mIteration, mCurrentPid, mHostTraceOutputDir);
            if (traceFile != null) {
                mTraceFiles.add(traceFile);
            }
        } catch (DeviceNotAvailableException e) {
            throw new RuntimeException(
                    "Failed to stop Perfetto tracing or pull trace file from device", e);
        } finally {
            mIteration++;
            mCurrentPid = null;
        }
    }

    @Override
    public Kpi assertThreshold() {
        try {
            if (mTraceFiles.size() != mIteration) {
                String errorMsg =
                        String.format(
                                "Expected %d trace files (one per iteration), but only collected"
                                        + " %d",
                                mIteration, mTraceFiles.size());
                return new Kpi(
                        KPI_NAME, "Incomplete trace data", FailureDescription.create(errorMsg));
            }

            List<Double> durations = new ArrayList<>();
            for (File traceFile : mTraceFiles) {
                durations.add(parseUserSwitchDuration(traceFile, mTraceProcessor));
            }

            double calculatedMedian = calculateMedian(durations);
            if (calculatedMedian > mThreshold) {
                String failureMessage =
                        String.format(
                                "Median user switch latency %.2f ms exceeded threshold %.2f ms",
                                calculatedMedian, mThreshold);
                return new Kpi(KPI_NAME, failureMessage, FailureDescription.create(failureMessage));
            }

            String summary =
                    String.format(
                            "UserSwitchLatencyMetric Summary:\n"
                                    + "Median user switch latency was: %.2f ms\n",
                            calculatedMedian);
            return new Kpi(KPI_NAME, summary, /* failure= */ null);
        } catch (RuntimeException | JSONException e) {
            return new Kpi(KPI_NAME, "Trace processor failed", createTestFailure(e));
        }
    }

    @Override
    public List<LogData> getRawLogData() {
        if (mUserSwitchEventsJson.isEmpty() && mTraceFiles.isEmpty()) {
            return Collections.emptyList();
        }

        List<LogData> rawLogData = new ArrayList<>();
        for (int i = 0; i < mUserSwitchEventsJson.size(); i++) {
            rawLogData.add(
                    new LogData(
                            KPI_NAME + "_Events_" + i,
                            LogDataType.JSON,
                            new ByteArrayInputStreamSource(
                                    mUserSwitchEventsJson
                                            .get(i)
                                            .getBytes(StandardCharsets.UTF_8))));
        }

        for (int i = 0; i < mTraceFiles.size(); i++) {
            rawLogData.add(
                    new LogData(
                            KPI_NAME + "_Trace_" + i,
                            LogDataType.PERFETTO,
                            new FileInputStreamSource(mTraceFiles.get(i))));
        }

        return rawLogData;
    }

    @Override
    public void cleanUp() {
        mPerfettoHelper.cleanupDeviceArtifacts(mDevice, CONFIG_PATH_ON_DEVICE);
        cleanupHostTraceFiles();
    }

    private String loadConfig(String resourcePath) throws ConfigurationException {
        try (InputStream in = getClass().getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new ConfigurationException("Could not find config: " + resourcePath);
            }
            return StreamUtil.getStringFromStream(in);
        } catch (IOException e) {
            throw new ConfigurationException("Failed to load Perfetto config: " + resourcePath, e);
        }
    }

    private void pushConfig(ITestDevice device, String configContent, String configPathOnDevice)
            throws DeviceNotAvailableException, IOException {
        if (!device.pushString(configContent, configPathOnDevice)) {
            throw new IOException("Failed to push Perfetto config to device.");
        }
        CLog.i("UserSwitchLatencyMetric: Pushed Perfetto config to " + configPathOnDevice);
    }

    private double parseUserSwitchDuration(File traceFile, TraceProcessorHelper traceProcessor)
            throws JSONException {
        JSONObject root = traceProcessor.getMetrics(traceFile, ANDROID_AUTO_MULTIUSER);
        JSONArray userSwitchArray =
                root.getJSONObject(ANDROID_AUTO_MULTIUSER).getJSONArray(USER_SWITCH);
        if (userSwitchArray == null || userSwitchArray.length() == 0) {
            throw new JSONException("Trace processor did not yield " + USER_SWITCH);
        }

        mUserSwitchEventsJson.add(userSwitchArray.toString());

        for (int i = 0; i < userSwitchArray.length(); i++) {
            JSONObject userSwitch = userSwitchArray.getJSONObject(i);
            boolean matchesStart =
                    userSwitch.optString("start_event", "").startsWith(mExpectedStartEvent);
            boolean matchesEnd = userSwitch.optString("end_event", "").equals(mExpectedEndEvent);
            if (!matchesStart || !matchesEnd) {
                continue;
            }
            return userSwitch.getDouble(DURATION_MS);
        }

        throw new NoSuchElementException(
                String.format(
                        "No user switch event matched the expected criteria (start=%s, end=%s)."
                                + " Found %d events.",
                        mExpectedStartEvent, mExpectedEndEvent, userSwitchArray.length()));
    }

    private double calculateMedian(List<Double> durations) {
        Collections.sort(durations);
        int size = durations.size();
        int mid = size / 2;

        return (size % 2 == 0)
                ? (durations.get(mid - 1) + durations.get(mid)) / 2.0
                : durations.get(mid);
    }

    private void cleanupHostTraceFiles() {
        for (File traceFile : mTraceFiles) {
            traceFile.delete();
        }
        mTraceFiles.clear();

        if (mIsGeneratedTraceDir) {
            mHostTraceOutputDir.delete();
        }
    }

    private FailureDescription createTestFailure(Throwable t) {
        return FailureDescription.create(StreamUtil.getStackTrace(t), FailureStatus.TEST_FAILURE)
                .setCause(t);
    }
}
