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

package com.android.perflib.ivi.helpers;

import com.android.compatibility.common.tradefed.build.CompatibilityBuildHelper;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.RunUtil;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;

/** Helper class to run trace_processor_shell on the host. */
public class TraceProcessorHelper {
    private static final long DEFAULT_TIMEOUT_MS = 20_000;
    private final String mTraceProcessorPath;

    /**
     * Constructs a new TraceProcessorHelper.
     *
     * @param buildInfo The build info used to locate the trace_processor_shell.
     * @throws FileNotFoundException If the trace_processor_shell cannot be found.
     */
    public TraceProcessorHelper(IBuildInfo buildInfo) throws FileNotFoundException {
        CompatibilityBuildHelper buildHelper = new CompatibilityBuildHelper(buildInfo.clone());
        mTraceProcessorPath = buildHelper.getTestFile("trace_processor_shell").getAbsolutePath();
    }

    /**
     * Gets standard perfetto metrics from a trace file.
     *
     * @param traceFile The trace file to process.
     * @param metricName The name of the perfetto metric to run (e.g., "android_auto_multiuser").
     * @return The JSONObject output from trace_processor_shell.
     */
    public JSONObject getMetrics(File traceFile, String metricName) {
        String[] cmd =
                new String[] {
                    mTraceProcessorPath,
                    traceFile.getPath(),
                    "--run-metrics",
                    metricName,
                    "--metrics-output=json"
                };
        CommandResult result = RunUtil.getDefault().runTimedCmd(DEFAULT_TIMEOUT_MS, cmd);

        if (result.getStatus() != CommandStatus.SUCCESS) {
            throw new RuntimeException("Trace processor execution failed: " + result.getStderr());
        }

        try {
            return new JSONObject(result.getStdout());
        } catch (JSONException e) {
            throw new RuntimeException("Failed to parse trace processor output as JSON", e);
        }
    }
}
