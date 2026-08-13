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
import com.android.tradefed.result.TestDescription;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class ExceptionsTest {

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
        mMetrics.add(new DummyMetric());

        Mockito.doReturn(mBuildInfo).when(mTestInfo).getBuildInfo();
        Mockito.doReturn(mBuildInfo).when(mBuildInfo).clone();
        Mockito.doReturn(mMetrics).when(mConfig).getConfigurationObjectList("metric");
    }

    @Test
    public void testRun_withAssertionError() throws Exception {
        final AssertionError assertionError = new AssertionError("Setup failed");
        final AtomicBoolean cleanupCalled = new AtomicBoolean(false);

        BasePerformanceTest test =
                new BasePerformanceTest() {
                    @Override
                    public void setUp() throws DeviceNotAvailableException {
                        throw assertionError;
                    }

                    @Override
                    public void triggerCuj() throws DeviceNotAvailableException {}

                    @Override
                    public void cleanUp() throws DeviceNotAvailableException {
                        cleanupCalled.set(true);
                    }
                };

        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Assert.assertTrue("Cleanup should be called for AssertionError", cleanupCalled.get());

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());
        Assert.assertTrue(failureCaptor.getValue().getErrorMessage().contains("Setup failed"));

        Mockito.verify(mListener, Mockito.times(1)).testEnded(Mockito.any(), Mockito.anyMap());
        Mockito.verify(mListener, Mockito.times(1))
                .testRunEnded(Mockito.anyLong(), Mockito.anyMap());
    }

    @Test
    public void testRun_withSeriousError() throws Exception {
        final OutOfMemoryError oomError = new OutOfMemoryError("Out of memory");
        final AtomicBoolean cleanupCalled = new AtomicBoolean(false);

        BasePerformanceTest test =
                new BasePerformanceTest() {
                    @Override
                    public void setUp() throws DeviceNotAvailableException {
                        throw oomError;
                    }

                    @Override
                    public void triggerCuj() throws DeviceNotAvailableException {}

                    @Override
                    public void cleanUp() throws DeviceNotAvailableException {
                        cleanupCalled.set(true);
                    }
                };
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        try {
            test.run(mTestInfo, mListener);
            Assert.fail("OutOfMemoryError should be rethrown");
        } catch (OutOfMemoryError e) {
            Assert.assertEquals(oomError, e);
        }

        Assert.assertFalse("Cleanup should not be called for serious Error", cleanupCalled.get());

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());
        Assert.assertTrue(failureCaptor.getValue().getErrorMessage().contains("Out of memory"));

        Mockito.verify(mListener, Mockito.times(1)).testEnded(Mockito.any(), Mockito.anyMap());
        Mockito.verify(mListener, Mockito.times(1))
                .testRunEnded(Mockito.anyLong(), Mockito.anyMap());
    }

    @Test
    public void testRun_withCleanupFailure() throws Exception {
        final DeviceNotAvailableException expectedException =
                new DeviceNotAvailableException("Device gone", "serial");

        BasePerformanceTest test =
                new BasePerformanceTest() {
                    @Override
                    public void triggerCuj() throws DeviceNotAvailableException {}

                    @Override
                    public void cleanUp() throws DeviceNotAvailableException {
                        throw expectedException;
                    }
                };
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        try {
            test.run(mTestInfo, mListener);
            Assert.fail("DeviceNotAvailableException should propagate");
        } catch (DeviceNotAvailableException e) {
            Assert.assertEquals(expectedException, e);
        }

        Mockito.verify(mListener, Mockito.times(1)).testEnded(Mockito.any(), Mockito.anyMap());
        Mockito.verify(mListener, Mockito.times(1))
                .testRunEnded(Mockito.anyLong(), Mockito.anyMap());
        Mockito.verify(mListener, Mockito.never())
                .testFailed(
                        Mockito.any(TestDescription.class), Mockito.any(FailureDescription.class));
    }

    public static class DummyMetric implements Metric {
        @Override
        public void init(ITestDevice device, MetricConfig metricConfig) {}

        @Override
        public void startSession() {}

        @Override
        public void stopSession() {}

        @Override
        public Kpi assertThreshold() {
            return new Kpi("DummyMetric", "passed", null);
        }

        @Override
        public void cleanUp() {}

        @Override
        public List<LogData> getRawLogData() {
            return new ArrayList<>();
        }
    }
}
