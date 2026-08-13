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
package com.android.perflib.core.tests;

import com.android.perflib.core.base.BasePerformanceTest;
import com.android.perflib.core.metrics.Kpi;
import com.android.perflib.core.metrics.Metric;
import com.android.perflib.core.metrics.MetricConfig;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.InputStreamSource;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.proto.TestRecordProto.FailureStatus;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class MetricLifecycleTest {

    private ITestInvocationListener mListener;
    private IConfiguration mConfig;
    private TestInformation mTestInfo;
    private ITestDevice mDevice;
    private List<Metric> mMetrics;
    private IBuildInfo mBuildInfo;

    @Before
    public void setUp() {
        mListener = Mockito.mock(ITestInvocationListener.class);
        mConfig = Mockito.mock(IConfiguration.class);
        mTestInfo = Mockito.mock(TestInformation.class);
        mDevice = Mockito.mock(ITestDevice.class);
        mBuildInfo = Mockito.mock(IBuildInfo.class);
        mMetrics = new ArrayList<>();

        Mockito.doReturn(mBuildInfo).when(mTestInfo).getBuildInfo();
        Mockito.doReturn(mBuildInfo).when(mBuildInfo).clone();
        Mockito.doReturn(mMetrics).when(mConfig).getConfigurationObjectList("metric");
    }

    @Test
    public void testMetricLifecycle() throws Exception {
        LifecycleVerifierMetric metric = new LifecycleVerifierMetric();
        mMetrics.add(metric);

        final AtomicReference<String> capturedContent = new AtomicReference<>();
        Mockito.doAnswer(
                        invocation -> {
                            InputStreamSource source = invocation.getArgument(2);
                            try (InputStream is = source.createInputStream()) {
                                capturedContent.set(new String(is.readAllBytes()));
                            }
                            return null;
                        })
                .when(mListener)
                .testLog(
                        Mockito.eq("LifecycleVerifierMetric_summary"),
                        Mockito.eq(LogDataType.TEXT),
                        Mockito.any(InputStreamSource.class));

        MetricLifecyclePerfTest test = new MetricLifecyclePerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Mockito.verify(mListener, Mockito.never())
                .testRunFailed(Mockito.any(FailureDescription.class));

        Assert.assertEquals("Init: true, Start: true, Stop: true", capturedContent.get());
        Assert.assertTrue(metric.mCleanUpCalled);
    }

    @Test
    public void testMetricLifecycle_cleanUpExceptionDoesNotBlockOtherMetrics() throws Exception {
        Metric throwingMetric = Mockito.mock(Metric.class);
        Mockito.doThrow(new RuntimeException("CleanUp failed")).when(throwingMetric).cleanUp();
        LifecycleVerifierMetric normalMetric = new LifecycleVerifierMetric();

        mMetrics.add(throwingMetric);
        mMetrics.add(normalMetric);

        MetricLifecyclePerfTest test = new MetricLifecyclePerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Mockito.verify(throwingMetric, Mockito.times(1)).cleanUp();
        Assert.assertTrue(normalMetric.mCleanUpCalled);
    }

    @Test
    public void testMetricLifecycle_withFailingMetric() throws Exception {
        FailingMetric metric = new FailingMetric();
        mMetrics.add(metric);

        Mockito.doReturn(mMetrics).when(mConfig).getConfigurationObjectList("metric");

        MetricLifecyclePerfTest test = new MetricLifecyclePerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), Mockito.eq(metric.getFailure()));
        Mockito.verify(mListener, Mockito.never())
                .testLog(
                        Mockito.eq("FailingMetric_summary"),
                        Mockito.any(LogDataType.class),
                        Mockito.any(InputStreamSource.class));
    }

    @Test
    public void testMetricLifecycle_noMetricsConfigured() throws Exception {
        Mockito.doReturn(null).when(mConfig).getConfigurationObjectList("metric");

        MetricLifecyclePerfTest test = new MetricLifecyclePerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1)).testRunFailed(failureCaptor.capture());

        FailureDescription failure = failureCaptor.getValue();
        Assert.assertEquals("No metrics configured.", failure.getErrorMessage());
        Assert.assertEquals(FailureStatus.INFRA_FAILURE, failure.getFailureStatus());

        Mockito.verify(mListener, Mockito.never())
                .testRunStarted(Mockito.anyString(), Mockito.anyInt());
        Mockito.verify(mListener, Mockito.never())
                .testRunEnded(Mockito.anyLong(), Mockito.anyMap());
    }

    public static class MetricLifecyclePerfTest extends BasePerformanceTest {

        @Override
        public void triggerCuj() throws DeviceNotAvailableException {}
    }

    public static class LifecycleVerifierMetric implements Metric {
        private boolean mInitCalled = false;
        private boolean mStartSessionCalled = false;
        private boolean mStopSessionCalled = false;
        private boolean mCleanUpCalled = false;

        @Override
        public void init(ITestDevice device, MetricConfig metricConfig) {
            mInitCalled = true;
        }

        @Override
        public void startSession() {
            mStartSessionCalled = true;
        }

        @Override
        public void stopSession() {
            mStopSessionCalled = true;
        }

        @Override
        public Kpi assertThreshold() {
            boolean success = mInitCalled && mStartSessionCalled && mStopSessionCalled;
            String summary =
                    String.format(
                            "Init: %b, Start: %b, Stop: %b",
                            mInitCalled, mStartSessionCalled, mStopSessionCalled);
            FailureDescription failure = success ? null : FailureDescription.create(summary);
            return new Kpi("LifecycleVerifierMetric", summary, failure);
        }

        @Override
        public void cleanUp() {
            mCleanUpCalled = true;
        }

        @Override
        public List<LogData> getRawLogData() {
            return new ArrayList<>();
        }
    }

    public static class FailingMetric extends LifecycleVerifierMetric {
        private FailureDescription mFailure;

        @Override
        public Kpi assertThreshold() {
            mFailure = FailureDescription.create("Always fails");
            return new Kpi("FailingMetric", "Always fails", mFailure);
        }

        public FailureDescription getFailure() {
            return mFailure;
        }
    }
}
