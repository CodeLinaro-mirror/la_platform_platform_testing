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
package com.android.perflib.core.metrics;

import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.result.InputStreamSource;
import com.android.tradefed.result.LogDataType;

import java.util.List;

/**
 * A performance metric processor within the PerfLib framework.
 *
 * <p>Handles initialization, per-iteration data collection sessions, and threshold evaluation.
 */
public interface Metric {

    /**
     * Initializes the metric processor classes prior to executing the test iterations. Invoked
     * during the initial setup phase of the performance test.
     *
     * @param device The primary hardware device allocated to the test.
     * @param metricConfig The runtime setup and environment configurations relevant to the metrics.
     * @throws ConfigurationException if the metric is not properly configured.
     */
    void init(ITestDevice device, MetricConfig metricConfig) throws ConfigurationException;

    /**
     * Starts a data collection session for a singular test iteration. Invoked immediately before
     * triggering the Critical User Journey (CUJ).
     */
    void startSession();

    /**
     * Stops the data collection session and saves the metric data for the current iteration.
     * Invoked immediately after the CUJ execution concludes.
     */
    void stopSession();

    /**
     * Aggregates the collected metrics across all iterations and evaluates them against the
     * configured threshold.
     *
     * @return A {@link Kpi} object containing the evaluation result and success/failure status.
     */
    Kpi assertThreshold();

    /**
     * Cleans up any resources or state associated with the metric processor. Invoked during the
     * cleanup phase of the performance test.
     */
    void cleanUp();

    /** Data class that stores the raw performance data used by the metric. */
    final class LogData {
        private final String mMetricName;
        private final LogDataType mDataType;
        private final InputStreamSource mResults;

        public LogData(String metricName, LogDataType dataType, InputStreamSource results) {
            mMetricName = metricName;
            mDataType = dataType;
            mResults = results;
        }

        public String getMetricName() {
            return mMetricName;
        }

        public LogDataType getDataType() {
            return mDataType;
        }

        public InputStreamSource getResults() {
            return mResults;
        }
    }

    /** Provides access to the data streams containing the performance data. */
    List<LogData> getRawLogData();
}
