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
package com.android.perflib.core.base;

import com.android.perflib.core.metrics.Kpi;
import com.android.perflib.core.metrics.Metric;
import com.android.perflib.core.metrics.MetricConfig;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.IConfigurationReceiver;
import com.android.tradefed.config.Option;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.ByteArrayInputStreamSource;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.InputStreamSource;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.MultiFailureDescription;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.result.proto.TestRecordProto.FailureStatus;
import com.android.tradefed.testtype.IDeviceTest;
import com.android.tradefed.testtype.IRemoteTest;
import com.android.tradefed.testtype.ITestFilterReceiver;
import com.android.tradefed.util.StreamUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/**
 * Base class for performance tests.
 *
 * <p>It provides a standard execution flow with concrete steps that could be overridden by any
 * subclass implementation to accommodate for changing flows.
 */
public abstract class BasePerformanceTest
        implements IRemoteTest, IDeviceTest, IConfigurationReceiver, ITestFilterReceiver {

    private IConfiguration mConfig;
    private ITestDevice mDevice;
    private List<Metric> mMetrics;

    @Option(name = "iterations", description = "Number of iterations to run.")
    private int mIterations = 1;

    @Option(
            name = "test-method-name",
            description = "The test method name to report in Tradefed test lifecycle events.")
    private String mTestMethodName = "performanceTest";

    @Override
    public void run(TestInformation testInfo, ITestInvocationListener listener)
            throws DeviceNotAvailableException {
        TestConfig.applyOverrides(this, mConfig);
        List<?> configMetrics = mConfig.getConfigurationObjectList("metric");
        if (configMetrics == null || configMetrics.isEmpty()) {
            listener.testRunFailed(
                    FailureDescription.create(
                            "No metrics configured.", FailureStatus.INFRA_FAILURE));
            return;
        }
        mMetrics = (List<Metric>) configMetrics;

        long startTime = System.currentTimeMillis();
        TestDescription testId = new TestDescription(getClass().getName(), mTestMethodName);
        boolean doCleanup = true;
        try {
            // For now we only allow 1 test per run. This limitation comes from Tradefed
            // not allowing <test> tags to have nested <object> tags, which means that our
            // configuration files are limited to have 1 <test> tag because matching metrics
            // to tests would become underspecified.
            listener.testRunStarted(getClass().getSimpleName(), /* testCount= */ 1);
            listener.testStarted(testId);

            setUp();

            ITestDevice device = getDevice();
            for (Metric metric : mMetrics) {
                IBuildInfo buildInfo = testInfo.getBuildInfo().clone();
                metric.init(device, new MetricConfig(buildInfo));
            }

            for (int i = 0; i < mIterations; i++) {
                runIteration(i);
            }

            List<FailureDescription> failures = new ArrayList<>();
            for (Metric metric : mMetrics) {
                Kpi kpi = metric.assertThreshold();
                if (kpi.succeeded()) {
                    logKpiSummary(listener, kpi);
                } else {
                    failures.add(kpi.getFailure());
                }
                logRawMetricData(listener, metric);
            }

            if (failures.size() == 1) {
                listener.testFailed(testId, failures.get(0));
            } else if (failures.size() > 1) {
                listener.testFailed(testId, new MultiFailureDescription(failures));
            }
        } catch (Exception e) {
            listener.testFailed(testId, createTestFailure(e));
        } catch (Error e) {
            listener.testFailed(testId, createTestFailure(e));
            if (!(e instanceof AssertionError)) {
                doCleanup = false;
                throw e;
            }
        } finally {
            try {
                if (doCleanup) {
                    cleanUp();
                }
            } finally {
                listener.testEnded(testId, new HashMap<String, String>());
                long elapsedTime = System.currentTimeMillis() - startTime;
                // We are not processing runMetrics for now.
                listener.testRunEnded(elapsedTime, /* runMetrics= */ new HashMap<String, String>());
            }
        }
    }

    /**
     * Set up the test environment before the test run starts.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     * @throws ConfigurationException if the test is misconfigured.
     */
    public void setUp() throws DeviceNotAvailableException, ConfigurationException {}

    /**
     * Run a single iteration of the performance test.
     *
     * @param iteration The index of the current iteration.
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void runIteration(int iteration) throws DeviceNotAvailableException {
        setUpIteration();
        for (Metric metric : mMetrics) {
            metric.startSession();
        }
        triggerCuj();
        for (Metric metric : mMetrics) {
            metric.stopSession();
        }
    }

    /**
     * Set up the test environment before each iteration.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void setUpIteration() throws DeviceNotAvailableException {}

    /**
     * Trigger the Critical User Journey (CUJ) for the performance test.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public abstract void triggerCuj() throws DeviceNotAvailableException;

    /**
     * Clean up the test environment after the test run finishes.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void cleanUp() throws DeviceNotAvailableException {
        for (Metric metric : mMetrics) {
            try {
                metric.cleanUp();
            } catch (Exception e) {
                CLog.e(e);
            }
        }
    }

    protected void logKpiSummary(ITestInvocationListener listener, Kpi kpi) {
        try (ByteArrayInputStreamSource source =
                new ByteArrayInputStreamSource(kpi.getSummary().getBytes())) {
            listener.testLog(kpi.getMetricName() + "_summary", LogDataType.TEXT, source);
        }
    }

    protected void logRawMetricData(ITestInvocationListener listener, Metric metric) {
        for (Metric.LogData logData : metric.getRawLogData()) {
            try (InputStreamSource source = logData.getResults()) {
                listener.testLog(logData.getMetricName(), logData.getDataType(), source);
            }
        }
    }

    @Override
    public void setConfiguration(IConfiguration configuration) {
        mConfig = configuration;
    }

    @Override
    public void setDevice(ITestDevice device) {
        mDevice = device;
    }

    @Override
    public ITestDevice getDevice() {
        return mDevice;
    }

    @Override
    public void addIncludeFilter(String filter) {}

    @Override
    public void addExcludeFilter(String filter) {}

    @Override
    public void addAllIncludeFilters(Set<String> filters) {}

    @Override
    public void addAllExcludeFilters(Set<String> filters) {}

    @Override
    public void clearIncludeFilters() {}

    @Override
    public void clearExcludeFilters() {}

    @Override
    public Set<String> getIncludeFilters() {
        return Collections.emptySet();
    }

    @Override
    public Set<String> getExcludeFilters() {
        return Collections.emptySet();
    }

    private FailureDescription createTestFailure(Throwable t) {
        return FailureDescription.create(StreamUtil.getStackTrace(t), FailureStatus.TEST_FAILURE)
                .setCause(t);
    }
}
