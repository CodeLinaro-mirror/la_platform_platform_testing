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
import com.android.perflib.ivi.helpers.JankCollectionHelper;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.Option;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.result.FailureDescription;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/** Metric that collects jank metrics (gfxinfo) for specified packages. */
public class AppJankMetric implements Metric {

    private static final String KPI_METRIC_NAME = "AppJankMetric";

    @Option(
            name = "package-name",
            mandatory = true,
            description = "Package name to track jank metrics for.")
    private String mPackageName;

    @Option(
            name = "jank-percent-threshold",
            description =
                    "Threshold for janky frames percentage. If the average percentage across all"
                            + " iterations exceeds this threshold, the KPI fails.")
    private Double mJankPercentThreshold;

    private JankCollectionHelper mHelper;
    private String mJankPercentKey;
    private final Collection<Double> mCollectedMetrics = new ArrayList<>();
    private int mIterations;

    @Override
    public void init(ITestDevice device, MetricConfig metricConfig) throws ConfigurationException {
        if (mPackageName.trim().isEmpty()) {
            throw new ConfigurationException("package-name option cannot be empty.");
        }
        mHelper = new JankCollectionHelper(device);
        mHelper.addTrackedPackages(mPackageName);
        mJankPercentKey = String.join("_", "gfxinfo", mPackageName, "janky_frames_percent");
    }

    @Override
    public void startSession() {
        mHelper.startCollecting();
    }

    @Override
    public void stopSession() {
        mIterations++;
        mHelper.stopCollecting();
        Map<String, Double> metrics = mHelper.getMetrics();

        if (metrics.containsKey(mJankPercentKey)) {
            mCollectedMetrics.add(metrics.get(mJankPercentKey));
        }
    }

    @Override
    public Kpi assertThreshold() {
        if (mIterations != mCollectedMetrics.size()) {
            String failureMessage =
                    String.format(
                            "Jank metrics collection count (%d) mismatch with iterations count"
                                    + " (%d) for package %s",
                            mCollectedMetrics.size(), mIterations, mPackageName);
            return new Kpi(KPI_METRIC_NAME, null, FailureDescription.create(failureMessage));
        }

        OptionalDouble average =
                mCollectedMetrics.stream().mapToDouble(Double::doubleValue).average();
        if (!average.isPresent()) {
            return new Kpi(
                    KPI_METRIC_NAME,
                    null,
                    FailureDescription.create("Could not calculate average jank percentage"));
        }
        double averageJankPercent = average.getAsDouble();

        if (mJankPercentThreshold != null && averageJankPercent > mJankPercentThreshold) {
            String failureMessage =
                    String.format(
                            "Average janky frames percent (%.2f%%) exceeded threshold"
                                    + " (%.2f%%) for package %s",
                            averageJankPercent, mJankPercentThreshold, mPackageName);
            return new Kpi(KPI_METRIC_NAME, null, FailureDescription.create(failureMessage));
        }

        String summary =
                String.format(
                        "%s Summary:\nAverage janky frames percent for %s: %.2f%%\n",
                        KPI_METRIC_NAME, mPackageName, averageJankPercent);
        return new Kpi(KPI_METRIC_NAME, summary, null);
    }

    @Override
    public void cleanUp() {}

    @Override
    public List<LogData> getRawLogData() {
        return Collections.emptyList();
    }
}
