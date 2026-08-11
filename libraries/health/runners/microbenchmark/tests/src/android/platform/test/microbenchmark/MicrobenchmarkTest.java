/*
 * Copyright (C) 2018 The Android Open Source Project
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
package android.platform.test.microbenchmark;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import static org.junit.Assume.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import android.content.Context;
import android.device.collectors.BaseMetricListener.IterationMetadata;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.platform.test.microbenchmark.Microbenchmark.NoMetricAfter;
import android.platform.test.microbenchmark.Microbenchmark.NoMetricBefore;
import android.platform.test.microbenchmark.Microbenchmark.TerminateEarlyException;
import android.platform.test.rule.TestWatcher;
import android.platform.test.rule.TracePointRule;

import androidx.test.InstrumentationRegistry;
import androidx.test.internal.runner.TestRequestBuilder;

import org.junit.After;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestRule;
import org.junit.runner.Description;
import org.junit.runner.JUnitCore;
import org.junit.runner.Request;
import org.junit.runner.Result;
import org.junit.runner.RunWith;
import org.junit.runner.notification.Failure;
import org.junit.runner.notification.RunNotifier;
import org.junit.runners.JUnit4;
import org.junit.runners.model.InitializationError;
import org.junit.runners.model.Statement;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;

/**
 * Unit tests for the {@link Microbenchmark} runner.
 */
@RunWith(JUnit4.class)
public final class MicrobenchmarkTest {
    // Static logs are needed to validate dynamic rules and tests that use TestRequestBuilder, where
    // objects are instantiated with reflection and not directly accessible.
    private static List<String> sLogs = new ArrayList<>();
    // Holds the state of the instrumentation args before each test for restoring after. Some tests
    // need to manipulate the arguments directly, as the underlying object is instantiated through
    // reflection and thus not directly manipulate-able.
    private Bundle mArgumentsBeforeTest;

    @Before
    public void setUp() {
        sLogs.clear();
        mArgumentsBeforeTest = InstrumentationRegistry.getArguments();
    }

    @After
    public void restoreArguments() {
        InstrumentationRegistry.registerInstance(
                InstrumentationRegistry.getInstrumentation(), mArgumentsBeforeTest);
    }

    /**
     * Tests that iterations are respected for microbenchmark tests.
     */
    @Test
    public void testIterationCount() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "10");
        Microbenchmark microbench = new Microbenchmark(BasicTest.class, args);
        assertThat(microbench.testCount()).isEqualTo(10);
    }

    public static class BasicTest {
        @Test
        public void doNothingTest() { }
    }

    /**
     * Tests that {@link TracePointRule} and {@link TightMethodRule}s are properly ordered.
     *
     * Before --> TightBefore --> Trace (begin) --> Test --> Trace(end) --> TightAfter --> After
     */
    @Test
    public void testFeatureExecutionOrder() throws InitializationError {
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingTest.class);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testFailed_reportsFailure_andRunsAfterMethods() throws InitializationError {
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingFailedTest.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isFalse();
        assertThat(result.getFailureCount()).isEqualTo(1);

        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingFailedTest)",
                        "end",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    @Ignore("b/472473305")
    // TODO: b/472473305 - Currently, an assumption failure in the @NoMetricBefore annotation will
    // cause the @After and @NoMetricAfter methods to not run. Re-enable this test when that bug
    // is fixed.
    public void testAssumptionFailed_inNoMetricBefore_reportsFailure_andRunsAfterMethods()
            throws InitializationError {
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(AssumptionFailedNoMetricBeforeTest.class);

        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(result.getAssumptionFailureCount()).isEqualTo(1);
        assertThat(result.getFailureCount()).isEqualTo(0);

        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "AssumptionFailedTest#noMetricBefore",
                        "@Before",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testAssumptionFailed_inBefore_reportsFailure_andRunsAfterMethods()
            throws InitializationError {
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(AssumptionFailedBeforeTest.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isTrue();
        assertThat(result.getAssumptionFailureCount()).isEqualTo(1);
        assertThat(result.getFailureCount()).isEqualTo(0);
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "AssumptionFailedTest#before",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testAssumptionFailed_inTest_reportsFailure_andRunsAfterMethods()
            throws InitializationError {
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(AssumptionFailedDuringTest.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isTrue();
        assertThat(result.getAssumptionFailureCount()).isEqualTo(1);
        assertThat(result.getFailureCount()).isEqualTo(0);
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod(android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "AssumptionFailedDuringTest)",
                        "AssumptionFailedTest#test",
                        "end",
                        // TODO: b/472473305 - Currently, "@TightMethodRule after" does not run.
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testAssumptionFailed_inAfter_reportsFailure_andRunsAfterMethods()
            throws InitializationError {
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(AssumptionFailedAfterTest.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isTrue();
        assertThat(result.getAssumptionFailureCount()).isEqualTo(1);
        assertThat(result.getFailureCount()).isEqualTo(0);
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod(android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "AssumptionFailedAfterTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "AssumptionFailedTest#after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testAssumptionFailed_inNoMetricAfter_reportsFailure_andRunsAfterMethods()
            throws InitializationError {
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(AssumptionFailedNoMetricAfterTest.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isTrue();
        assertThat(result.getAssumptionFailureCount()).isEqualTo(1);
        assertThat(result.getFailureCount()).isEqualTo(0);
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod(android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "AssumptionFailedNoMetricAfterTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "AssumptionFailedTest#noMetricAfter",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    /**
     * Tests that superclass and subclass @NoMetricBefore and @NoMetricAfter methods are run in
     * order.
     */
    @Test
    public void testFeatureExecutionOrder_withSubclasses() throws InitializationError {
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(GrandchildClassLoggingTest.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore", // parent class
                        "@NoMetricBefore: child class",
                        "@NoMetricBefore: grandchild class",
                        "@Before", // parent class
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "GrandchildClassLoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After", // parent class
                        "@NoMetricAfter: grandchild class",
                        "@NoMetricAfter: child class",
                        "@NoMetricAfter", // parent class
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testNoMetricBeforeFailure_reportsFailedTest() throws InitializationError {
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingNoMetricBeforeFailure.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isFalse();
        assertThat(result.getRunCount()).isEqualTo(1);
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testNoMetricAfterFailure_runsTestBodyAndReportsFailedTest() throws InitializationError {
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingNoMetricAfterFailure.class);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isFalse();
        assertThat(result.getRunCount()).isEqualTo(1);
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingNoMetricAfterFailure)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    /**
     * Test iterations number are added to the test name with default suffix.
     *
     * Before --> TightBefore --> Trace (begin) with suffix @1 --> Test --> Trace(end)
     *  --> TightAfter --> After --> Before --> TightBefore --> Trace (begin) with suffix @2
     *  --> Test --> Trace(end) --> TightAfter --> After
     */
    @Test
    public void testMultipleIterationsWithRename() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "true");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingTest.class, args);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod$1("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod$2("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    /**
     * Test iterations number are added to the test name with custom suffix.
     *
     * Before --> TightBefore --> Trace (begin) with suffix --1 --> Test --> Trace(end)
     *  --> TightAfter --> After --> Before --> TightBefore --> Trace (begin) with suffix --2
     *   --> Test --> Trace(end) --> TightAfter --> After
     */
    @Test
    public void testMultipleIterationsWithDifferentSuffix() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "true");
        args.putString("iteration-separator", "--");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingTest.class, args);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod--1("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod--2("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testMultipleIterationsWithRename_iterationAnnotationPresent()
            throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "true");
        args.putString("iteration-separator", "--");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingTestIterationTest.class, args);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@Rule starting, iteration = 1",
                        "begin: testMethod--1("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTestIterationTest)",
                        "testMethod",
                        "end",
                        "@Rule finished, iteration = 1",
                        "@Rule starting, iteration = 2",
                        "begin: testMethod--2("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTestIterationTest)",
                        "testMethod",
                        "end",
                        "@Rule finished, iteration = 2")
                .inOrder();
    }

    /**
     * Test iteration number are not added to the test name when explictly disabled.
     *
     * Before --> TightBefore --> Trace (begin) --> Test --> Trace(end) --> TightAfter
     *  --> After
     */
    @Test
    public void testMultipleIterationsWithoutRename() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "1");
        args.putString("rename-iterations", "false");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingTest.class, args);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    /** Test that the microbenchmark will terminate if the battery is too low. */
    @Test
    public void testStopsEarly_ifBatteryLevelIsBelowThreshold() throws InitializationError {
        Bundle args = new Bundle();
        args.putString(Microbenchmark.MIN_BATTERY_LEVEL_OPTION, "50");
        args.putString(Microbenchmark.MAX_BATTERY_DRAIN_OPTION, "20");
        Microbenchmark runner = Mockito.spy(new Microbenchmark(LoggingTest.class, args));
        doReturn(true).when(runner).hasBattery();
        doReturn(49).when(runner).getBatteryLevel();

        RunNotifier notifier = Mockito.mock(RunNotifier.class);
        runner.run(notifier);

        ArgumentCaptor<Failure> failureCaptor = ArgumentCaptor.forClass(Failure.class);
        verify(notifier).fireTestFailure(failureCaptor.capture());

        Failure failure = failureCaptor.getValue();
        Throwable throwable = failure.getException();
        assertTrue(
                String.format(
                        "Exception was not a TerminateEarlyException. Instead, it was: %s",
                        throwable.getClass()),
                throwable instanceof TerminateEarlyException);
        assertThat(throwable)
                .hasMessageThat()
                .matches("Terminating early.*battery level.*threshold.");
    }

    /** Test that the microbenchmark will terminate if the battery is too low. */
    @Test
    public void testStopsEarly_ifBatteryDrainIsAboveThreshold() throws InitializationError {
        Bundle args = new Bundle();
        args.putString(Microbenchmark.MIN_BATTERY_LEVEL_OPTION, "40");
        args.putString(Microbenchmark.MAX_BATTERY_DRAIN_OPTION, "20");
        Microbenchmark runner = Mockito.spy(new Microbenchmark(LoggingTest.class, args));
        doReturn(true).when(runner).hasBattery();
        doReturn(80).doReturn(50).when(runner).getBatteryLevel();

        RunNotifier notifier = Mockito.mock(RunNotifier.class);
        runner.run(notifier);

        ArgumentCaptor<Failure> failureCaptor = ArgumentCaptor.forClass(Failure.class);
        verify(notifier).fireTestFailure(failureCaptor.capture());

        Failure failure = failureCaptor.getValue();
        Throwable throwable = failure.getException();
        assertTrue(
                String.format(
                        "Exception was not a TerminateEarlyException. Instead, it was: %s",
                        throwable.getClass()),
                throwable instanceof TerminateEarlyException);
        assertThat(throwable)
                .hasMessageThat()
                .matches("Terminating early.*battery drain.*threshold.");
    }

    /** Test that the microbenchmark will not terminate early if no battery is present. */
    @Test
    public void testDoesNotStopEarly_ifNoBatteryPresent() throws InitializationError {
        Bundle args = new Bundle();
        args.putString(Microbenchmark.MIN_BATTERY_LEVEL_OPTION, "50");
        Microbenchmark runner = Mockito.spy(new Microbenchmark(LoggingTest.class, args));
        doReturn(false).when(runner).hasBattery();

        RunNotifier notifier = Mockito.mock(RunNotifier.class);
        runner.run(notifier);

        verify(notifier, never()).fireTestFailure(any());
    }

    /** Test that the microbenchmark will align starting with the battery charge counter. */
    @Test
    public void testAlignWithBatteryChargeCounter() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("align-with-charge-counter", "true");
        args.putString("counter-decrement-timeout_ms", "5000");

        Microbenchmark runner = Mockito.spy(new Microbenchmark(LoggingTest.class, args));
        doReturn(99999)
                .doReturn(99999)
                .doReturn(99999)
                .doReturn(88888)
                .when(runner)
                .getBatteryChargeCounter();
        doReturn(10L).when(runner).getCounterPollingInterval();

        RunNotifier notifier = Mockito.mock(RunNotifier.class);

        Thread thread =
                new Thread(
                        new Runnable() {
                            public void run() {
                                runner.run(notifier);
                            }
                        });

        thread.start();
        SystemClock.sleep(20);
        verify(notifier, never()).fireTestStarted(any(Description.class));
        SystemClock.sleep(200);
        verify(notifier).fireTestStarted(any(Description.class));
    }

    /** Test that the microbenchmark counter alignment will time out if there's no change. */
    @Test
    public void testAlignWithBatteryChargeCounter_timesOut() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("align-with-charge-counter", "true");
        args.putString("counter-decrement-timeout_ms", "300");

        Microbenchmark runner = Mockito.spy(new Microbenchmark(LoggingTest.class, args));
        doReturn(99999).when(runner).getBatteryChargeCounter();
        doReturn(100L).when(runner).getCounterPollingInterval();

        RunNotifier notifier = Mockito.mock(RunNotifier.class);

        Thread thread =
                new Thread(
                        new Runnable() {
                            public void run() {
                                runner.run(notifier);
                            }
                        });

        thread.start();
        SystemClock.sleep(100);
        verify(notifier, never()).fireTestStarted(any(Description.class));
        SystemClock.sleep(300);
        verify(notifier).fireTestStarted(any(Description.class));
    }

    /**
     * Test successive iteration will not be executed when the terminate on test fail
     * option is enabled.
     */
    @Test
    public void testTerminateOnTestFailOptionEnabled() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "false");
        args.putString("terminate-on-test-fail", "true");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingFailedTest.class, args);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isFalse();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingFailedTest)",
                        "end",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    /**
     * Test successive iteration will be executed when the terminate on test fail
     * option is disabled.
     */
    @Test
    public void testTerminateOnTestFailOptionDisabled() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "false");
        args.putString("terminate-on-test-fail", "false");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingFailedTest.class, args);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isFalse();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingFailedTest)",
                        "end",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingFailedTest)",
                        "end",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testCreationFailed_terminateOnFailEnabled_testIsNotExecuted() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "false");
        args.putString("terminate-on-test-fail", "true");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingTestCreationFailure.class, args);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isFalse();
        assertThat(result.getFailureCount()).isEqualTo(3);
        // Only the first iteration fails at the test creation step.
        assertThat(result.getFailures().get(0).getMessage()).isEqualTo("I failed.");
        // But because each iteration still needs to get reported for our tooling, we see 1
        // additional failure per iteration.
        assertThat(result.getFailures().get(1).getMessage())
                .isEqualTo("Terminating early because test creation failed.");
        assertThat(result.getFailures().get(2).getMessage())
                .isEqualTo("Terminating early because test creation failed.");

        // Empty logs proves that the test is not executed.
        assertThat(sLogs).isEmpty();
    }

    @Test
    public void testCreationFailed_terminateOnFailDisabled_testIsNotExecuted() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "false");
        args.putString("terminate-on-test-fail", "false");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(
                LoggingTestCreationFailure.class, args);

        Result result = new JUnitCore().run(loggingRunner);

        assertThat(result.wasSuccessful()).isFalse();
        assertThat(result.getFailureCount()).isEqualTo(2);
        // Each iteration fails at the test creation step.
        assertThat(result.getFailures().get(0).getMessage()).isEqualTo("I failed.");
        assertThat(result.getFailures().get(1).getMessage()).isEqualTo("I failed.");

        // Empty logs proves that the test is not executed.
        assertThat(sLogs).isEmpty();
    }

    /** Test dynamic test rule injection. */
    @Test
    public void testDynamicTestRuleInjection() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "false");
        args.putString("terminate-on-test-fail", "false");
        args.putString(
                Microbenchmark.DYNAMIC_INNER_TEST_RULES_OPTION, LoggingRule1.class.getName());
        args.putString(
                Microbenchmark.DYNAMIC_OUTER_TEST_RULES_OPTION, LoggingRule2.class.getName());
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(LoggingTestWithRules.class, args);
        new JUnitCore().run(loggingRunner);
        assertThat(sLogs)
                .containsExactly(
                        "@ClassRule hardcoded starting",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Rule rule 2 starting",
                        "@Rule hardcoded starting",
                        "@Rule rule 1 starting",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingTestWithRules)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@Rule rule 1 finished",
                        "@Rule hardcoded finished",
                        "@Rule rule 2 finished",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Rule rule 2 starting",
                        "@Rule hardcoded starting",
                        "@Rule rule 1 starting",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingTestWithRules)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@Rule rule 1 finished",
                        "@Rule hardcoded finished",
                        "@Rule rule 2 finished",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@ClassRule hardcoded finished")
                .inOrder();
    }

    /** Test dynamic class rule injection. */
    @Test
    public void testDynamicClassRuleInjection() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "false");
        args.putString("terminate-on-test-fail", "false");
        args.putString(
                Microbenchmark.DYNAMIC_INNER_CLASS_RULES_OPTION, LoggingRule1.class.getName());
        args.putString(
                Microbenchmark.DYNAMIC_OUTER_CLASS_RULES_OPTION, LoggingRule2.class.getName());
        LoggingMicrobenchmark loggingRunner =
                new LoggingMicrobenchmark(LoggingTestWithRules.class, args);
        new JUnitCore().run(loggingRunner);
        assertThat(sLogs)
                .containsExactly(
                        "@Rule rule 2 starting",
                        "@ClassRule hardcoded starting",
                        "@Rule rule 1 starting",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Rule hardcoded starting",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingTestWithRules)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@Rule hardcoded finished",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Rule hardcoded starting",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest"
                                + "$LoggingTestWithRules)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@Rule hardcoded finished",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@Rule rule 1 finished",
                        "@ClassRule hardcoded finished",
                        "@Rule rule 2 finished")
                .inOrder();
    }

    @Test
    public void testSupportsIterationRenamingWithAndroidXClassAnnotationInclusion()
            throws Exception {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "true");
        injectArguments(args);
        Request request =
                new TestRequestBuilder()
                        // Should run because it has the annotation.
                        .addTestClass(
                                "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                        + "AnnotatedLoggingTest")
                        // Should not run because it does not have the annotation.
                        .addTestClass(
                                "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                        + "LoggingTest")
                        .addAnnotationInclusionFilter(
                                "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                        + "TestAnnotation")
                        .build();
        Result result = new JUnitCore().run(request);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod$1("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "AnnotatedLoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod$2("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "AnnotatedLoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testSupportsIterationRenamingWithAndroidXClassAnnotationExclusion()
            throws Exception {
        Bundle args = new Bundle();
        args.putString("iterations", "2");
        args.putString("rename-iterations", "true");
        injectArguments(args);
        Request request =
                new TestRequestBuilder()
                        .addTestClass(
                                "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                        + "AnnotatedLoggingTest")
                        .addAnnotationExclusionFilter(
                                "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                        + "TestAnnotation")
                        .build();
        Result result = new JUnitCore().run(request);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs).isEmpty();
    }

    @Test
    public void testTrackLifecycleDurations() throws InitializationError {
        android.app.Instrumentation mockInstrumentation =
                Mockito.mock(android.app.Instrumentation.class);
        Context mockContext = Mockito.mock(Context.class);
        BatteryManager mockBatteryManager = Mockito.mock(BatteryManager.class);
        Mockito.when(mockContext.getSystemService(Context.BATTERY_SERVICE))
                .thenReturn(mockBatteryManager);
        Mockito.when(mockInstrumentation.getContext()).thenReturn(mockContext);
        android.app.Instrumentation originalInstrumentation =
                InstrumentationRegistry.getInstrumentation();
        Bundle originalArguments = InstrumentationRegistry.getArguments();

        try {
            InstrumentationRegistry.registerInstance(mockInstrumentation, originalArguments);

            LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingTest.class);
            new JUnitCore().run(loggingRunner);

            ArgumentCaptor<Bundle> bundleCaptor = ArgumentCaptor.forClass(Bundle.class);
            verify(mockInstrumentation, Mockito.atLeastOnce())
                    .sendStatus(Mockito.eq(2), bundleCaptor.capture());

            List<Bundle> capturedBundles = bundleCaptor.getAllValues();
            boolean foundTestDuration = false;
            boolean foundBeforeDuration = false;
            boolean foundAfterDuration = false;
            boolean foundNoMetricBeforeDuration = false;
            boolean foundNoMetricAfterDuration = false;

            for (Bundle b : capturedBundles) {
                for (String key : b.keySet()) {
                    if (key.equals("cb_health_atTest_testMethod_duration_ms")) {
                        foundTestDuration = true;
                    }
                    if (key.equals("cb_health_atBefore_beforeMethod_duration_ms")) {
                        foundBeforeDuration = true;
                    }
                    if (key.equals("cb_health_atAfter_afterMethod_duration_ms")) {
                        foundAfterDuration = true;
                    }
                    if (key.equals("cb_health_atNoMetricBefore_noMetricBeforeMethod_duration_ms")) {
                        foundNoMetricBeforeDuration = true;
                    }
                    if (key.equals("cb_health_atNoMetricAfter_noMetricAfterMethod_duration_ms")) {
                        foundNoMetricAfterDuration = true;
                    }
                }
            }

            assertTrue("Expected test duration metric", foundTestDuration);
            assertTrue("Expected before duration metric", foundBeforeDuration);
            assertTrue("Expected after duration metric", foundAfterDuration);
            assertTrue("Expected noMetricBefore duration metric", foundNoMetricBeforeDuration);
            assertTrue("Expected noMetricAfter duration metric", foundNoMetricAfterDuration);

        } finally {
            InstrumentationRegistry.registerInstance(originalInstrumentation, originalArguments);
        }
    }

    @Test
    public void testTrackRuleCountsAndDurations() throws InitializationError {
        android.app.Instrumentation mockInstrumentation =
                Mockito.mock(android.app.Instrumentation.class);
        Context mockContext = Mockito.mock(Context.class);
        BatteryManager mockBatteryManager = Mockito.mock(BatteryManager.class);
        Mockito.when(mockContext.getSystemService(Context.BATTERY_SERVICE))
                .thenReturn(mockBatteryManager);
        Mockito.when(mockInstrumentation.getContext()).thenReturn(mockContext);
        android.app.Instrumentation originalInstrumentation =
                InstrumentationRegistry.getInstrumentation();
        Bundle originalArguments = InstrumentationRegistry.getArguments();

        try {
            InstrumentationRegistry.registerInstance(mockInstrumentation, originalArguments);

            Microbenchmark runner = new Microbenchmark(RuleCountTest.class);
            new JUnitCore().run(runner);

            ArgumentCaptor<Bundle> bundleCaptor = ArgumentCaptor.forClass(Bundle.class);
            verify(mockInstrumentation, Mockito.atLeastOnce())
                    .sendStatus(Mockito.eq(2), bundleCaptor.capture());

            List<Bundle> capturedBundles = bundleCaptor.getAllValues();
            long classRuleCount = 0;
            long ruleCount = 0;
            long tightRuleCount = 0;

            boolean foundClassRuleDuration = false;
            boolean foundRuleDuration = false;
            boolean foundTightRuleDuration = false;

            for (Bundle b : capturedBundles) {
                classRuleCount += b.getLong("class_rule_MyTestWatcher_count", 0);
                ruleCount += b.getLong("rule_MyTestWatcher_count", 0);
                tightRuleCount += b.getLong("tight_rule_MyTestWatcher_count", 0);

                if (b.containsKey("cb_health_atClassRule_MyTestWatcher_duration_ms")) {
                    foundClassRuleDuration = true;
                }
                if (b.containsKey("cb_health_atRule_MyTestWatcher_duration_ms")) {
                    foundRuleDuration = true;
                }
                if (b.containsKey("cb_health_atTightRule_MyTestWatcher_duration_ms")) {
                    foundTightRuleDuration = true;
                }
            }

            assertEquals("Expected class rule count", 1, classRuleCount);
            assertEquals("Expected rule count", 2, ruleCount);
            assertEquals("Expected tight rule count", 2, tightRuleCount);

            assertTrue("Expected class rule duration", foundClassRuleDuration);
            assertTrue("Expected rule duration", foundRuleDuration);
            assertTrue("Expected tight rule duration", foundTightRuleDuration);

        } finally {
            InstrumentationRegistry.registerInstance(originalInstrumentation, originalArguments);
        }
    }

    private void injectArguments(Bundle extra) {
        Bundle args = mArgumentsBeforeTest.deepCopy();
        args.putAll(extra);
        InstrumentationRegistry.registerInstance(
                InstrumentationRegistry.getInstrumentation(), args);
    }

    /**
     * An extensions of the {@link Microbenchmark} runner that logs the start and end of collecting
     * traces. It also passes the operation log to the provided test {@code Class}, if it is a
     * {@link LoggingTest}. This is used for ensuring the proper order for evaluating test {@link
     * Statement}s.
     */
    public static class LoggingMicrobenchmark extends Microbenchmark {
        public LoggingMicrobenchmark(Class<?> klass) throws InitializationError {
            super(klass);
        }

        LoggingMicrobenchmark(Class<?> klass, Bundle arguments) throws InitializationError {
            super(klass, arguments);
        }

        @Override
        protected TracePointRule getTracePointRule() {
            return new LoggingTracePointRule();
        }

        class LoggingTracePointRule extends TracePointRule {
            @Override
            protected void beginSection(String sectionTag) {
                sLogs.add(String.format("begin: %s", sectionTag));
            }

            @Override
            protected void endSection() {
                sLogs.add("end");
            }
        }
    }

    /**
     * A test that logs {@link Before}, {@link After}, {@link Test}, and the logging {@link
     * TightMethodRule} included, used in conjunction with {@link LoggingMicrobenchmark} to
     * determine all {@link Statement}s are evaluated in the proper order.
     */
    @RunWith(Microbenchmark.class)
    public static class RuleCountTest {
        private static class MyTestWatcher extends org.junit.rules.TestWatcher {}

        @org.junit.ClassRule
        public static org.junit.rules.TestRule classRule1 = new MyTestWatcher();

        @Rule public org.junit.rules.TestRule rule1 = new MyTestWatcher();

        @Rule public org.junit.rules.TestRule rule2 = new MyTestWatcher();

        @Microbenchmark.TightMethodRule
        public org.junit.rules.TestRule tightRule1 = new MyTestWatcher();

        @Microbenchmark.TightMethodRule
        public org.junit.rules.TestRule tightRule2 = new MyTestWatcher();

        @Test
        public void testMethod() {}
    }

    @RunWith(LoggingMicrobenchmark.class)
    public static class LoggingTest {
        @Microbenchmark.TightMethodRule
        public TightRule orderRule = new TightRule();

        @Microbenchmark.NoMetricRule
        public NoMetricRule noMetricRule = new NoMetricRule();

        @NoMetricBefore
        public void noMetricBeforeMethod() {
            sLogs.add("@NoMetricBefore");
        }

        @Before
        public void beforeMethod() {
            sLogs.add("@Before");
        }

        @Test
        public void testMethod() {
            sLogs.add("@Test method body");
        }

        @After
        public void afterMethod() {
            sLogs.add("@After");
        }

        @NoMetricAfter
        public void noMetricAfterMethod() {
            sLogs.add("@NoMetricAfter");
        }

        class TightRule implements TestRule {
            @Override
            public Statement apply(Statement base, Description description) {
                return new Statement() {
                    @Override
                    public void evaluate() throws Throwable {
                        sLogs.add("@TightMethodRule before");
                        base.evaluate();
                        sLogs.add("@TightMethodRule after");
                    }
                };
            }
        }
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.TYPE, ElementType.METHOD})
    public @interface TestAnnotation {}

    @TestAnnotation
    @RunWith(LoggingMicrobenchmark.class)
    public static class AnnotatedLoggingTest extends LoggingTest {}

    public static class LoggingTestWithRules extends LoggingTest {
        @ClassRule
        public static TestRule hardCodedClassRule =
                new TestWatcher() {
                    @Override
                    public void starting(Description description) {
                        sLogs.add("@ClassRule hardcoded starting");
                    }

                    @Override
                    public void finished(Description description) {
                        sLogs.add("@ClassRule hardcoded finished");
                    }
                };

        @Rule
        public TestRule hardCodedRule =
                new TestWatcher() {
                    @Override
                    public void starting(Description description) {
                        sLogs.add("@Rule hardcoded starting");
                    }

                    @Override
                    public void finished(Description description) {
                        sLogs.add("@Rule hardcoded finished");
                    }
                };
    }

    public static class LoggingFailedTest extends LoggingTest {
        @Test
        public void testMethod() {
            throw new RuntimeException("I failed.");
        }
    }

    public static class AssumptionFailedNoMetricBeforeTest extends LoggingTest {
        @NoMetricBefore
        public void setUpAssume() {
            sLogs.add("AssumptionFailedTest#noMetricBefore");
            assumeFalse(true);
        }
    }

    public static class AssumptionFailedBeforeTest extends LoggingTest {
        @Before
        public void setUpAssume() {
            sLogs.add("AssumptionFailedTest#before");
            assumeFalse(true);
        }
    }

    public static class AssumptionFailedDuringTest extends LoggingTest {
        @Test
        @Override
        public void testMethod() {
            sLogs.add("AssumptionFailedTest#test");
            assumeFalse(true);
        }
    }

    public static class AssumptionFailedAfterTest extends LoggingTest {
        @After
        public void tearDownAssume() {
            sLogs.add("AssumptionFailedTest#after");
            assumeFalse(true);
        }
    }

    public static class AssumptionFailedNoMetricAfterTest extends LoggingTest {
        @NoMetricAfter
        public void tearDownAssume() {
            sLogs.add("AssumptionFailedTest#noMetricAfter");
            assumeFalse(true);
        }
    }

    @RunWith(LoggingMicrobenchmark.class)
    public static class LoggingTestIterationTest {
        @Rule
        public IterationLogRule rule = new IterationLogRule();

        @Test
        public void testMethod() {
            sLogs.add("testMethod");
        }

        public static class IterationLogRule extends TestWatcher {
            @Override
            public void starting(Description description) {
                sLogs.add("@Rule starting, iteration = " + extractIteration(description));
            }

            @Override
            public void finished(Description description) {
                sLogs.add("@Rule finished, iteration = " + extractIteration(description));
            }

            private int extractIteration(Description description) {
                for (Annotation annotation : description.getAnnotations()) {
                    if (annotation instanceof IterationMetadata) {
                        return ((IterationMetadata) annotation).getIteration();
                    }
                }
                return 0;
            }
        }
    }

    public static class LoggingTestCreationFailure extends LoggingTest {
        public LoggingTestCreationFailure() {
            throw new RuntimeException("I failed.");
        }
    }

    public static class LoggingNoMetricBeforeFailure extends LoggingTest {
        @NoMetricBefore
        public void noMetricBeforeFailure() {
            throw new RuntimeException("I failed.");
        }
    }

    public static class LoggingNoMetricAfterFailure extends LoggingTest {
        @NoMetricAfter
        public void noMetricAfterFailure() {
            throw new RuntimeException("I failed.");
        }
    }

    public static class LoggingRule1 extends TestWatcher {
        @Override
        public void starting(Description description) {
            sLogs.add("@Rule rule 1 starting");
        }

        @Override
        public void finished(Description description) {
            sLogs.add("@Rule rule 1 finished");
        }
    }

    public static class LoggingRule2 extends TestWatcher {
        @Override
        public void starting(Description description) {
            sLogs.add("@Rule rule 2 starting");
        }

        @Override
        public void finished(Description description) {
            sLogs.add("@Rule rule 2 finished");
        }
    }

    public static class NoMetricRule extends TestWatcher {
        @Override
        public void starting(Description description) {
            sLogs.add("@NoMetricRule starting");
        }

        @Override
        public void finished(Description description) {
            sLogs.add("@NoMetricRule finished");
        }
    }

    public static class ChildClassLoggingTest extends LoggingTest {
        /** */
        @NoMetricBefore
        public void childClassNoMetricBefore() {
            sLogs.add("@NoMetricBefore: child class");
        }

        /** */
        @NoMetricAfter
        public void childClassNoMetricAfter() {
            sLogs.add("@NoMetricAfter: child class");
        }
    }

    @RunWith(LoggingMicrobenchmark.class)
    public static class GrandchildClassLoggingTest extends ChildClassLoggingTest {
        /** */
        @NoMetricBefore
        public void grandchildClassNoMetricBefore() {
            sLogs.add("@NoMetricBefore: grandchild class");
        }

        /** */
        @NoMetricAfter
        public void grandchildClassNoMetricAfter() {
            sLogs.add("@NoMetricAfter: grandchild class");
        }
    }

    @Test
    public void testAdditionalArtifactIteration() throws InitializationError {
        android.app.Instrumentation mockInstrumentation =
                Mockito.mock(android.app.Instrumentation.class);
        Context mockContext = Mockito.mock(Context.class);
        BatteryManager mockBatteryManager = Mockito.mock(BatteryManager.class);
        Mockito.when(mockContext.getSystemService(Context.BATTERY_SERVICE))
                .thenReturn(mockBatteryManager);
        Mockito.when(mockInstrumentation.getContext()).thenReturn(mockContext);
        android.app.Instrumentation originalInstrumentation =
                InstrumentationRegistry.getInstrumentation();
        Bundle originalArguments = InstrumentationRegistry.getArguments();

        try {
            InstrumentationRegistry.registerInstance(mockInstrumentation, originalArguments);

            Bundle args = new Bundle();
            args.putString("iterations", "2");
            args.putString("rename-iterations", "true");
            args.putString("additional-artifact-iteration", "true");

            LoggingMicrobenchmark loggingRunner =
                    new LoggingMicrobenchmark(LoggingTest.class, args);
            Result result = new JUnitCore().run(loggingRunner);
            assertThat(result.wasSuccessful()).isTrue();

            // Verify sLogs shows 3 iterations executed (including the additional iteration)
            assertThat(sLogs)
                    .containsAtLeast(
                            "begin: testMethod$1("
                                    + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                    + "LoggingTest)",
                            "begin: testMethod$2("
                                    + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                    + "LoggingTest)",
                            "begin: testMethod$additional("
                                    + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                    + "LoggingTest)")
                    .inOrder();

            // Verify metrics
            ArgumentCaptor<Bundle> bundleCaptor = ArgumentCaptor.forClass(Bundle.class);
            verify(mockInstrumentation, Mockito.atLeastOnce())
                    .sendStatus(Mockito.eq(2), bundleCaptor.capture());

            List<Bundle> capturedBundles = bundleCaptor.getAllValues();
            boolean foundIteration1Metric = false;
            boolean foundIteration2Metric = false;
            boolean foundIteration3Metric = false;
            int tightRuleMetricCount = 0;

            for (Bundle b : capturedBundles) {
                for (String key : b.keySet()) {
                    if (key.equals("cb_health_atTest_testMethod_1_duration_ms")) {
                        foundIteration1Metric = true;
                    }
                    if (key.equals("cb_health_atTest_testMethod_2_duration_ms")) {
                        foundIteration2Metric = true;
                    }
                    if (key.equals("cb_health_atTest_testMethod_additional_duration_ms")) {
                        foundIteration3Metric = true;
                    }
                    if (key.equals("cb_health_atTightRule_TightRule_duration_ms")) {
                        tightRuleMetricCount++;
                    }
                }
            }

            assertTrue("Expected iteration 1 metric", foundIteration1Metric);
            assertTrue("Expected iteration 2 metric", foundIteration2Metric);
            assertThat(foundIteration3Metric).isTrue();
            assertThat(tightRuleMetricCount).isEqualTo(3); // MetricTrackingRule still tracks it

        } finally {
            InstrumentationRegistry.registerInstance(originalInstrumentation, originalArguments);
        }
    }

    @Test
    public void testIterationCountWithPreWarming() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "10");
        args.putString("pre-warming-iterations", "2");
        Microbenchmark microbench = new Microbenchmark(BasicTest.class, args);
        // Total count should be 10 (target) + 2 (pre-warming) = 12
        assertThat(microbench.testCount()).isEqualTo(12);
    }

    @Test
    public void testMultipleIterationsWithPreWarming() throws InitializationError {
        Bundle args = new Bundle();
        args.putString("iterations", "1");
        args.putString("pre-warming-iterations", "1");
        args.putString("rename-iterations", "true");
        LoggingMicrobenchmark loggingRunner = new LoggingMicrobenchmark(LoggingTest.class, args);
        Result result = new JUnitCore().run(loggingRunner);
        assertThat(result.wasSuccessful()).isTrue();
        assertThat(sLogs)
                .containsExactly(
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod$prewarm1("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished",
                        "@NoMetricRule starting",
                        "@NoMetricBefore",
                        "@Before",
                        "@TightMethodRule before",
                        "begin: testMethod$1("
                                + "android.platform.test.microbenchmark.MicrobenchmarkTest$"
                                + "LoggingTest)",
                        "@Test method body",
                        "end",
                        "@TightMethodRule after",
                        "@After",
                        "@NoMetricAfter",
                        "@NoMetricRule finished")
                .inOrder();
    }

    @Test
    public void testPreWarmingBypassesMetrics() throws InitializationError {
        android.app.Instrumentation mockInstrumentation =
                Mockito.mock(android.app.Instrumentation.class);
        Context mockContext = Mockito.mock(Context.class);
        BatteryManager mockBatteryManager = Mockito.mock(BatteryManager.class);
        Mockito.when(mockContext.getSystemService(Context.BATTERY_SERVICE))
                .thenReturn(mockBatteryManager);
        Mockito.when(mockInstrumentation.getContext()).thenReturn(mockContext);
        android.app.Instrumentation originalInstrumentation =
                InstrumentationRegistry.getInstrumentation();
        Bundle originalArguments = InstrumentationRegistry.getArguments();

        try {
            InstrumentationRegistry.registerInstance(mockInstrumentation, originalArguments);

            Bundle args = new Bundle();
            args.putString("iterations", "1");
            args.putString("pre-warming-iterations", "1");
            args.putString("rename-iterations", "true");

            LoggingMicrobenchmark loggingRunner =
                    new LoggingMicrobenchmark(LoggingTest.class, args);
            new JUnitCore().run(loggingRunner);

            ArgumentCaptor<Bundle> bundleCaptor = ArgumentCaptor.forClass(Bundle.class);
            verify(mockInstrumentation, Mockito.atLeastOnce())
                    .sendStatus(Mockito.eq(2), bundleCaptor.capture());

            List<Bundle> capturedBundles = bundleCaptor.getAllValues();
            boolean foundTargetMetric = false;
            boolean foundPrewarmMetric = false;

            for (Bundle b : capturedBundles) {
                for (String key : b.keySet()) {
                    if (key.equals("cb_health_atTest_testMethod_1_duration_ms")) {
                        foundTargetMetric = true;
                    }
                    if (key.contains("prewarm")) {
                        foundPrewarmMetric = true;
                    }
                }
            }

            assertTrue("Expected target iteration metric", foundTargetMetric);
            assertFalse(
                    "Pre-warming iteration should not produce performance metrics",
                    foundPrewarmMetric);

        } finally {
            InstrumentationRegistry.registerInstance(originalInstrumentation, originalArguments);
        }
    }
}
