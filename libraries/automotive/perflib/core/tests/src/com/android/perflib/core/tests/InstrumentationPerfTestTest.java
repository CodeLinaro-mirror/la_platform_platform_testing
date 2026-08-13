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

import com.android.ddmlib.IDevice;
import com.android.ddmlib.IShellOutputReceiver;
import com.android.perflib.core.base.InstrumentationPerfTest;
import com.android.perflib.core.metrics.Kpi;
import com.android.perflib.core.metrics.Metric;
import com.android.perflib.core.metrics.MetricConfig;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.result.CollectingTestListener;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.TestDescription;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class InstrumentationPerfTestTest {

    private ITestInvocationListener mListener;
    private IConfiguration mConfig;
    private TestInformation mTestInfo;
    private ITestDevice mDevice;
    private IDevice mIDevice;
    private IBuildInfo mBuildInfo;
    private List<Metric> mMetrics;
    private TestImpl mTest;

    private static final String TEST_CLASS = "com.example.SomeClass";
    private static final String TEST_METHOD = "someMethod";

    @Before
    public void setUp() throws Exception {
        mListener = Mockito.mock(ITestInvocationListener.class);
        mConfig = Mockito.mock(IConfiguration.class);
        mTestInfo = Mockito.mock(TestInformation.class);
        mDevice = Mockito.mock(ITestDevice.class);
        mIDevice = Mockito.mock(IDevice.class);
        mBuildInfo = Mockito.mock(IBuildInfo.class);
        mMetrics = new ArrayList<>();
        mMetrics.add(new DummyMetric());

        Mockito.doReturn(mBuildInfo).when(mTestInfo).getBuildInfo();
        Mockito.doReturn(mBuildInfo).when(mBuildInfo).clone();
        Mockito.doReturn(mMetrics).when(mConfig).getConfigurationObjectList("metric");
        Mockito.doReturn(mIDevice).when(mDevice).getIDevice();
        Mockito.doReturn(0).when(mDevice).getCurrentUser();

        Mockito.doAnswer(
                        invocation -> {
                            IShellOutputReceiver receiver = invocation.getArgument(1);
                            byte[] data = "instrumentation:pkg/runner (target=target)\n".getBytes();
                            receiver.addOutput(data, 0, data.length);
                            receiver.flush();
                            return null;
                        })
                .when(mDevice)
                .executeShellCommand(Mockito.eq("pm list instrumentation"), Mockito.any());

        mTest = new TestImpl();
        mTest.setConfiguration(mConfig);
        mTest.setDevice(mDevice);
    }

    @Test
    public void testRunDeviceTest_success() throws Exception {
        final TestDescription testId = new TestDescription(TEST_CLASS, TEST_METHOD);
        Mockito.doAnswer(
                        invocation -> {
                            CollectingTestListener listener = invocation.getArgument(2);
                            listener.testRunStarted("run", 1);
                            listener.testStarted(testId);
                            listener.testEnded(testId, new HashMap<String, String>());
                            listener.testRunEnded(10, new HashMap<String, String>());
                            return true;
                        })
                .when(mDevice)
                .runInstrumentationTestsAsUser(
                        Mockito.any(), Mockito.anyInt(), Mockito.any(CollectingTestListener.class));

        mTest.run(mTestInfo, mListener);

        // Verify no failure was reported, and test completed
        Mockito.verify(mListener, Mockito.never())
                .testFailed(
                        Mockito.any(TestDescription.class), Mockito.any(FailureDescription.class));
        Mockito.verify(mListener, Mockito.times(1)).testEnded(Mockito.any(), Mockito.anyMap());
    }

    @Test
    public void testRunDeviceTest_startFailure() throws Exception {
        Mockito.doReturn(false)
                .when(mDevice)
                .runInstrumentationTestsAsUser(
                        Mockito.any(), Mockito.anyInt(), Mockito.any(CollectingTestListener.class));

        mTest.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());
        Assert.assertTrue(
                failureCaptor
                        .getValue()
                        .getErrorMessage()
                        .contains("failed to start or was interrupted"));
    }

    @Test
    public void testRunDeviceTest_runFailure() throws Exception {
        Mockito.doAnswer(
                        invocation -> {
                            CollectingTestListener listener = invocation.getArgument(2);
                            listener.testRunStarted("run", 1);
                            listener.testRunFailed(FailureDescription.create("Runner crashed"));
                            listener.testRunEnded(10, new HashMap<String, String>());
                            return true;
                        })
                .when(mDevice)
                .runInstrumentationTestsAsUser(
                        Mockito.any(), Mockito.anyInt(), Mockito.any(CollectingTestListener.class));

        mTest.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());
        String errorMsg = failureCaptor.getValue().getErrorMessage();
        Assert.assertTrue(
                "Missing expected error message prefix. Actual:\n" + errorMsg,
                errorMsg.contains("Failed to successfully run device tests for run on user 0"));
        Assert.assertTrue(
                "Missing runner crash message. Actual:\n" + errorMsg,
                errorMsg.contains("Runner crashed"));
    }

    @Test
    public void testRunDeviceTest_testFailure() throws Exception {
        final TestDescription testId = new TestDescription(TEST_CLASS, TEST_METHOD);
        final String remoteStack =
                "java.lang.AssertionError: expected same\n"
                        + "  at SomeClass.someMethod(SomeClass.java:10)";

        Mockito.doAnswer(
                        invocation -> {
                            CollectingTestListener listener = invocation.getArgument(2);
                            listener.testRunStarted("run", 1);
                            listener.testStarted(testId);
                            listener.testFailed(testId, remoteStack);
                            listener.testEnded(testId, new HashMap<String, String>());
                            listener.testRunEnded(10, new HashMap<String, String>());
                            return true;
                        })
                .when(mDevice)
                .runInstrumentationTestsAsUser(
                        Mockito.any(), Mockito.anyInt(), Mockito.any(CollectingTestListener.class));

        mTest.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());

        String errorMsg = failureCaptor.getValue().getErrorMessage();
        Assert.assertTrue(
                "Missing RemoteDeviceTestException. Actual:\n" + errorMsg,
                errorMsg.contains("RemoteDeviceTestException"));
        Assert.assertTrue(
                "Missing header. Actual:\n" + errorMsg,
                errorMsg.contains("Device test(s) failed:"));
        Assert.assertTrue(
                "Missing test name. Actual:\n" + errorMsg,
                errorMsg.contains("SomeClass#someMethod"));
        Assert.assertTrue(
                "Missing remote stack. Actual:\n" + errorMsg, errorMsg.contains(remoteStack));
    }

    @Test
    public void testRunDeviceTest_multiTestFailure() throws Exception {
        final TestDescription testId1 = new TestDescription("Class1", "method1");
        final String stack1 = "stack1";
        final TestDescription testId2 = new TestDescription("Class2", "method2");
        final String stack2 = "stack2";

        Mockito.doAnswer(
                        invocation -> {
                            CollectingTestListener listener = invocation.getArgument(2);
                            listener.testRunStarted("run", 2);

                            listener.testStarted(testId1);
                            listener.testFailed(testId1, stack1);
                            listener.testEnded(testId1, new HashMap<String, String>());

                            listener.testStarted(testId2);
                            listener.testFailed(testId2, stack2);
                            listener.testEnded(testId2, new HashMap<String, String>());

                            listener.testRunEnded(10, new HashMap<String, String>());
                            return true;
                        })
                .when(mDevice)
                .runInstrumentationTestsAsUser(
                        Mockito.any(), Mockito.anyInt(), Mockito.any(CollectingTestListener.class));

        mTest.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());

        String errorMsg = failureCaptor.getValue().getErrorMessage();
        Assert.assertTrue(
                "Missing RemoteDeviceTestException. Actual:\n" + errorMsg,
                errorMsg.contains("RemoteDeviceTestException"));
        Assert.assertTrue(
                "Missing header. Actual:\n" + errorMsg,
                errorMsg.contains("Device test(s) failed:"));

        Assert.assertTrue(
                "Missing test 1 info. Actual:\n" + errorMsg,
                errorMsg.contains("Class1#method1: stack1"));
        Assert.assertTrue(
                "Missing test 2 info. Actual:\n" + errorMsg,
                errorMsg.contains("Class2#method2: stack2"));
    }

    @Test
    public void testRunDeviceTest_emptyResults() throws Exception {
        Mockito.doAnswer(
                        invocation -> {
                            CollectingTestListener listener = invocation.getArgument(2);
                            listener.testRunStarted("run", 0);
                            listener.testRunEnded(10, new HashMap<String, String>());
                            return true;
                        })
                .when(mDevice)
                .runInstrumentationTestsAsUser(
                        Mockito.any(), Mockito.anyInt(), Mockito.any(CollectingTestListener.class));

        mTest.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());
        Assert.assertTrue(
                failureCaptor.getValue().getErrorMessage().contains("No tests were executed"));
    }

    @Test
    public void testRunDeviceTest_runnerNotFound() throws Exception {
        // We use a package name that is not in the mocked pm list instrumentation output ("pkg")
        TestImpl testWithNoRunner =
                new TestImpl() {
                    @Override
                    public void triggerCuj() throws DeviceNotAvailableException {
                        runDeviceTest(
                                "pkg_not_installed", TEST_CLASS, TEST_METHOD, new HashMap<>());
                    }
                };
        testWithNoRunner.setConfiguration(mConfig);
        testWithNoRunner.setDevice(mDevice);

        testWithNoRunner.run(mTestInfo, mListener);

        ArgumentCaptor<FailureDescription> failureCaptor =
                ArgumentCaptor.forClass(FailureDescription.class);
        Mockito.verify(mListener, Mockito.times(1))
                .testFailed(Mockito.any(), failureCaptor.capture());
        String errorMsg = failureCaptor.getValue().getErrorMessage();
        Assert.assertTrue(errorMsg.contains("IllegalStateException"));
        Assert.assertTrue(
                errorMsg.contains(
                        "No runner was defined and couldn't dynamically find one for package:"
                                + " pkg_not_installed"));
    }

    private static class TestImpl extends InstrumentationPerfTest {
        @Override
        public void triggerCuj() throws DeviceNotAvailableException {
            runDeviceTest("pkg", TEST_CLASS, TEST_METHOD, new HashMap<>());
        }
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
