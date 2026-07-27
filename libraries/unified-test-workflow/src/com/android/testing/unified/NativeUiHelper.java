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

package com.android.testing.unified;

import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.CollectingTestListener;
import com.android.tradefed.result.ddmlib.RemoteAndroidTestRunner;

public class NativeUiHelper {
    private final ITestDevice mDevice;

    public NativeUiHelper(ITestDevice device) {
        this.mDevice = device;
    }

    public ITestDevice getDevice() {
        return mDevice;
    }

    /**
     * Launches an application on the device synchronously.
     *
     * @param packageName the package name of the app to launch
     * @throws Exception if the launch command fails
     */
    public void launchApp(String packageName) throws Exception {
        CLog.d("Launching package: " + packageName);
        mDevice.executeShellCommand(
                "am start -W -S -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "
                        + packageName);
    }

    /**
     * Performs a native click (tap) at the specified coordinates.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @throws Exception if the input command fails
     */
    public void click(int x, int y) throws Exception {
        CLog.d(String.format("Native click at (%d, %d)", x, y));
        mDevice.executeShellCommand(String.format("input tap %d %d", x, y));
    }

    /**
     * Performs a native swipe gesture on the device.
     *
     * @param startX the starting x coordinate
     * @param startY the starting y coordinate
     * @param endX the ending x coordinate
     * @param endY the ending y coordinate
     * @param durationMs the duration of the swipe in milliseconds
     * @throws Exception if the input command fails
     */
    public void swipe(int startX, int startY, int endX, int endY, int durationMs) throws Exception {
        CLog.d(
                String.format(
                        "Native swipe from (%d, %d) to (%d, %d) over %d ms",
                        startX, startY, endX, endY, durationMs));
        mDevice.executeShellCommand(
                String.format(
                        "input swipe %d %d %d %d %d", startX, startY, endX, endY, durationMs));
    }

    /**
     * Executes a raw ADB shell command on the device.
     *
     * @param command the command to execute
     * @return the output of the command
     * @throws Exception if the command execution fails
     */
    public String executeShellCommand(String command) throws Exception {
        CLog.d("Executing ADB shell command: " + command);
        return mDevice.executeShellCommand(command);
    }

    /**
     * Runs custom instrumentation tests on the device using Tradefed's RemoteAndroidTestRunner.
     *
     * @param packageName the package name of the instrumentation tests
     * @param runner the test runner class
     * @param testClassOrArgs the test class/method or raw args to pass
     * @return true if the instrumentation test run succeeded without failure
     * @throws Exception if execution fails
     */
    public boolean runHelperApkInstrumentation(
            String packageName, String runner, String testClassOrArgs) throws Exception {
        RemoteAndroidTestRunner testRunner =
                new RemoteAndroidTestRunner(packageName, runner, mDevice.getIDevice());
        if (testClassOrArgs != null && !testClassOrArgs.trim().isEmpty()) {
            String cleanArgs = testClassOrArgs.trim();
            if (cleanArgs.startsWith("-e class ")) {
                cleanArgs = cleanArgs.substring("-e class ".length()).trim();
            }
            if (!cleanArgs.isEmpty() && !cleanArgs.startsWith("-")) {
                if (cleanArgs.contains("#")) {
                    String[] parts = cleanArgs.split("#");
                    testRunner.setMethodName(parts[0], parts[1]);
                } else {
                    testRunner.setClassName(cleanArgs);
                }
            } else {
                java.util.regex.Pattern pattern =
                        java.util.regex.Pattern.compile(
                                "-e\\s+([^\\s]+)(?:\\s+(\"[^\"]*\"|'[^']*'|[^\\s]+))?");
                java.util.regex.Matcher matcher = pattern.matcher(cleanArgs);
                while (matcher.find()) {
                    String key = matcher.group(1);
                    String val = matcher.group(2);
                    if ("class".equals(key) && val != null) {
                        if (val.contains("#")) {
                            String[] parts = val.split("#");
                            testRunner.setMethodName(parts[0], parts[1]);
                        } else {
                            testRunner.setClassName(val);
                        }
                    } else if (val != null) {
                        if ((val.startsWith("\"") && val.endsWith("\""))
                                || (val.startsWith("'") && val.endsWith("'"))) {
                            val = val.substring(1, val.length() - 1);
                        }
                        testRunner.addInstrumentationArg(key, val);
                    } else {
                        testRunner.addInstrumentationArg(key, "true");
                    }
                }
            }
        }
        CollectingTestListener listener = new CollectingTestListener();
        CLog.d(
                String.format(
                        "Executing instrumentation test: %s/%s for %s",
                        packageName, runner, testClassOrArgs));
        boolean success = mDevice.runInstrumentationTests(testRunner, listener);
        if (!success && listener.getCurrentRunResults() != null) {
            CLog.w(
                    "Instrumentation tests reported failure: "
                            + listener.getCurrentRunResults().getRunFailureMessage());
        }
        return success;
    }
}
