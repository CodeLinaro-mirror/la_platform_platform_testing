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

import static org.junit.Assert.assertTrue;

import com.android.perflib.core.base.exception.RemoteDeviceTestException;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.result.CollectingTestListener;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.result.TestResult;
import com.android.tradefed.result.TestRunResult;
import com.android.tradefed.result.TestStatus;
import com.android.tradefed.result.ddmlib.DefaultRemoteAndroidTestRunner;
import com.android.tradefed.result.ddmlib.RemoteAndroidTestRunner;
import com.android.tradefed.util.ListInstrumentationParser;
import com.android.tradefed.util.ListInstrumentationParser.InstrumentationTarget;

import com.google.common.annotations.VisibleForTesting;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Base class for performance tests that execute instrumentation tests on the device.
 *
 * <p>Provides helper methods to run target-side tests and process results.
 */
public abstract class InstrumentationPerfTest extends BasePerformanceTest {

    /**
     * Runs an instrumentation test on the device.
     *
     * @param pkgName The package name of the instrumentation test.
     * @param testClassName The fully qualified test class name.
     * @param testMethodName The test method name.
     * @param instrumentationArgs Extra instrumentation arguments.
     * @throws DeviceNotAvailableException if the device is not available.
     */
    protected void runDeviceTest(
            String pkgName,
            String testClassName,
            String testMethodName,
            Map<String, String> instrumentationArgs)
            throws DeviceNotAvailableException {
        int userId = getDevice().getCurrentUser();
        TestRunResult testRunResult =
                doRunTest(
                        pkgName,
                        /* runner= */ null,
                        testClassName,
                        testMethodName,
                        userId,
                        instrumentationArgs);

        if (testRunResult.isRunFailure()) {
            throw new AssertionError(
                    "Failed to successfully run device tests for "
                            + testRunResult.getName()
                            + " on user "
                            + userId
                            + ": "
                            + testRunResult.getRunFailureMessage());
        }
        Map<TestDescription, TestResult> results = testRunResult.getTestResults();
        if (results.isEmpty()) {
            throw new AssertionError("No tests were executed in the remote instrumentation run.");
        }
        Map<TestDescription, TestResult> failedTests = new LinkedHashMap<>();
        for (Map.Entry<TestDescription, TestResult> entry : results.entrySet()) {
            if (entry.getValue().getResultStatus() != TestStatus.PASSED) {
                failedTests.put(entry.getKey(), entry.getValue());
            }
        }
        if (!failedTests.isEmpty()) {
            throw new RemoteDeviceTestException(failedTests);
        }
    }

    private TestRunResult doRunTest(
            String pkgName,
            String runner,
            String testClassName,
            String testMethodName,
            int userId,
            Map<String, String> instrumentationArgs)
            throws DeviceNotAvailableException {
        RemoteAndroidTestRunner testRunner = createTestRunner(pkgName, runner, getDevice());

        if (testClassName != null && testMethodName != null) {
            testRunner.setMethodName(testClassName, testMethodName);
        } else if (testClassName != null) {
            testRunner.setClassName(testClassName);
        }

        if (instrumentationArgs != null) {
            for (Map.Entry<String, String> entry : instrumentationArgs.entrySet()) {
                testRunner.addInstrumentationArg(entry.getKey(), entry.getValue());
            }
        }

        CollectingTestListener listener = new CollectingTestListener();
        ITestDevice device = getDevice();

        // Ensure userId is correct before starting instrumentation
        assertTrue(String.format("userId=%s (want >= 0)", userId), userId >= 0);
        assertTrue(
                String.format(
                        "Instrumentation run failed to start or was interrupted for test: %s.%s"
                                + " using runner %s in package %s",
                        testClassName, testMethodName, testRunner.getRunnerName(), pkgName),
                device.runInstrumentationTestsAsUser(testRunner, userId, listener));

        return listener.getCurrentRunResults();
    }

    RemoteAndroidTestRunner createTestRunner(
            String packageName, String runnerName, ITestDevice device)
            throws DeviceNotAvailableException {
        if (runnerName == null) {
            ListInstrumentationParser parser = getListInstrumentationParser();
            device.executeShellCommand("pm list instrumentation", parser);
            for (InstrumentationTarget target : parser.getInstrumentationTargets()) {
                if (packageName.equals(target.packageName)) {
                    runnerName = target.runnerName;
                    break;
                }
            }
        }
        // If the runner name is still null
        if (runnerName == null) {
            throw new IllegalStateException(
                    String.format(
                            "No runner was defined and couldn't dynamically find one for package:"
                                    + " %s",
                            packageName));
        }
        return new DefaultRemoteAndroidTestRunner(packageName, runnerName, device.getIDevice());
    }

    @VisibleForTesting
    ListInstrumentationParser getListInstrumentationParser() {
        return new ListInstrumentationParser();
    }
}
