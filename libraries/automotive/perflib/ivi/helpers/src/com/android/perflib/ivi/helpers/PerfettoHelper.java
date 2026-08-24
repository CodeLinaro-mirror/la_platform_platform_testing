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

import com.android.compatibility.common.util.PollingCheck;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.RunUtil;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Callable;

/** Helper class to interact with Perfetto on the device. */
public class PerfettoHelper {
    public static final String TRACE_PATH_ON_DEVICE_PATTERN =
            "/data/misc/perfetto-traces/trace_%s.perfetto-trace";

    private static final long POLLING_INTERVAL_MS = 100L;
    private static final long POLLING_TIMEOUT_MS = 60000L;

    /**
     * Starts tracing on the device using Perfetto.
     *
     * @param device The device to start tracing on.
     * @param configPathOnDevice The file path of the configuration on the device.
     * @param iteration The current iteration number.
     * @return The process ID of the Perfetto trace.
     * @throws DeviceNotAvailableException If the device is unavailable.
     */
    public String startTracing(ITestDevice device, String configPathOnDevice, int iteration)
            throws DeviceNotAvailableException {
        String tracePath = String.format(TRACE_PATH_ON_DEVICE_PATTERN, iteration);
        String perfettoCmd =
                String.format(
                        "perfetto -c %s --txt -o %s --background", configPathOnDevice, tracePath);

        CommandResult result = device.executeShellV2Command(perfettoCmd);
        if (result.getExitCode() != 0) {
            throw new RuntimeException(
                    String.format(
                            "Failed to start Perfetto trace. Exit code: %d, stderr: %s",
                            result.getExitCode(), result.getStderr()));
        }

        String pid = result.getStdout().trim();
        if (pid.isEmpty() || !pid.matches("\\d+")) {
            device.executeShellCommand("pkill perfetto");
            throw new RuntimeException(
                    String.format(
                            "Perfetto trace started but did not return a valid pid. Output: %s",
                            result.getStdout()));
        }

        CLog.i("Perfetto trace started with pid: " + pid);
        waitForAtraceEnabled(device);

        return pid;
    }

    /**
     * Stops the Perfetto trace and pulls the trace file from the device.
     *
     * @param device The device to pull the trace from.
     * @param iteration The current iteration number.
     * @param pid The process ID of the Perfetto trace to kill.
     * @param destDir The host destination directory.
     * @return The pulled trace file.
     * @throws DeviceNotAvailableException If the device is unavailable.
     */
    public File stopAndPullTrace(ITestDevice device, int iteration, String pid, File destDir)
            throws DeviceNotAvailableException {
        device.executeShellCommand("kill " + pid);

        boolean processDied =
                pollCondition(
                        () -> device.executeShellV2Command("kill -0 " + pid).getExitCode() != 0);
        if (!processDied) {
            throw new RuntimeException("Process " + pid + " failed to terminate within timeout.");
        }

        String tracePath = String.format(TRACE_PATH_ON_DEVICE_PATTERN, iteration);
        boolean fileExists = pollCondition(() -> device.doesFileExist(tracePath));
        if (!fileExists) {
            throw new RuntimeException("Trace file missing on device after timeout: " + tracePath);
        }

        destDir.mkdirs();
        File destFile = new File(destDir, new File(tracePath).getName());
        if (device.pullFile(tracePath, destFile)) {
            return destFile;
        }
        CLog.e("Failed to pull trace file to: %s", destFile.getAbsolutePath());
        return null;
    }

    /**
     * Cleans up config, and trace artifacts on the device.
     *
     * @param device The device to clean up artifacts from.
     * @param configPathOnDevice The file path of the configuration on the device.
     */
    public void cleanupDeviceArtifacts(ITestDevice device, String configPathOnDevice) {
        try {
            device.executeShellCommand("pkill perfetto");
            device.deleteFile(configPathOnDevice);
            device.executeShellCommand("rm -f " + String.format(TRACE_PATH_ON_DEVICE_PATTERN, "*"));
        } catch (DeviceNotAvailableException e) {
            CLog.i("PerfettoHelper: Failed to cleanup artifacts on device: %s", e.getMessage());
            throw new RuntimeException(e);
        }
    }

    /**
     * Blocks until atrace system properties indicate that tracing is active.
     *
     * <p>Perfetto asynchronously configures atrace categories by setting the {@code
     * debug.atrace.tags.enableflags} system property. Waiting for this property to become non-zero
     * ensures app processes have received the flag and will emit user-space trace slices (e.g.,
     * {@code Trace.beginSection()}). This prevents a race condition that drops crucial slices at
     * the beginning of the test.
     *
     * @param device The device to check the system properties on.
     * @throws DeviceNotAvailableException If the device drops offline during polling.
     */
    private void waitForAtraceEnabled(ITestDevice device) throws DeviceNotAvailableException {
        boolean enabled =
                pollCondition(
                        () -> {
                            String enableFlags =
                                    device.executeShellCommand(
                                                    "getprop debug.atrace.tags.enableflags")
                                            .trim();
                            return !enableFlags.isEmpty() && !"0".equals(enableFlags);
                        });
        if (!enabled) {
            CLog.w(
                    "atrace sysprop debug.atrace.tags.enableflags was not enabled within"
                            + " timeout.");
        }
    }

    private boolean pollCondition(Callable<Boolean> condition) throws DeviceNotAvailableException {
        try {
            return PollingCheck.check(
                    PollingCheck.DEFAULT_CLOCK, POLLING_INTERVAL_MS, POLLING_TIMEOUT_MS, condition);
        } catch (DeviceNotAvailableException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
