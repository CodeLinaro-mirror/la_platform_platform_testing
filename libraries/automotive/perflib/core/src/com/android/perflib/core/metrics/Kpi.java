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

import com.android.tradefed.result.FailureDescription;

/**
 * Key Performance Indicator (KPI) evaluation result.
 *
 * <p>Encapsulates the metric name and threshold execution state for TradeFed reporting.
 */
public class Kpi {
    private final String mMetricName;
    private final boolean mSucceeded;
    private final String mSummary;
    private final FailureDescription mFailure;

    public Kpi(String metricName, String summary, FailureDescription failure) {
        mMetricName = metricName;
        mSucceeded = (failure == null);
        mSummary = summary;
        mFailure = failure;
    }

    /**
     * Checks whether the metric succeeded to meet its defined threshold criteria. Used by the
     * BasePerformanceTest loop to determine if listener.testFailed(...) should trigger.
     *
     * @return true if the threshold evaluation succeeded; false if it failed.
     */
    public boolean succeeded() {
        return mSucceeded;
    }

    /**
     * Retrieves the name of the metric associated with this KPI evaluation.
     *
     * @return The metric name string.
     */
    public String getMetricName() {
        return mMetricName;
    }

    /**
     * Retrieves a detailed text summary regarding the evaluation result.
     *
     * @return A string detailing the test metric result status.
     */
    public String getSummary() {
        return mSummary;
    }

    /** Retrieves a detailed description of the failure of KPI. */
    public FailureDescription getFailure() {
        return mFailure;
    }
}
