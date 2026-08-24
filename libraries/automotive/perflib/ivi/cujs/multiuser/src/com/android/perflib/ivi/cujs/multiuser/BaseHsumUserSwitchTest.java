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

package com.android.perflib.ivi.cujs.multiuser;

import static org.junit.Assume.assumeTrue;

import com.android.compatibility.common.util.PollingCheck;
import com.android.perflib.core.base.BasePerformanceTest;
import com.android.tradefed.config.Option;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.UserInfo;
import com.android.tradefed.log.LogUtil.CLog;

import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Base abstract class for user switch performance tests on Headless System User mode (HSUM)
 * devices.
 */
// TODO(b/549259783): Make this test concurrent multiuser (MUMD) aware.
public abstract class BaseHsumUserSwitchTest extends BasePerformanceTest {

    private static final long POLLING_INTERVAL_MS = 500L;

    @Option(
            name = "from-user-id",
            description = "The ID of the user to switch from. Defaults to the current user.")
    protected int mFromUserId = -1;

    @Option(
            name = "to-user-id",
            description =
                    "The ID of the user to switch to. Defaults to discovering or creating a"
                            + " secondary user.")
    protected int mToUserId = -1;

    @Option(
            name = "user-switch-timeout-ms",
            description =
                    "Maximum duration in milliseconds to wait for user to unlock and target package"
                            + " to settle. Defaults to 2 minutes (120,000 ms) to accommodate slower"
                            + " devices.")
    protected long mUserSwitchTimeoutMs = 120_000L;

    @Option(
            name = "target-package",
            description =
                    "The target package name to wait for to be displayed before considering the"
                            + " user switch settled.")
    protected String mTargetPackage = "com.android.car.carlauncher";

    protected int mInitialUserId = -1;
    protected int mCreatedUserId = -1;

    @Override
    public void setUp() throws DeviceNotAvailableException, ConfigurationException {
        assumeTrue(
                "This test requires headless system user mode.",
                getDevice().isHeadlessSystemUserMode());

        mInitialUserId = getDevice().getCurrentUser();
        if (mFromUserId == -1) {
            mFromUserId = mInitialUserId;
        }

        Map<Integer, UserInfo> userInfos = Map.copyOf(getDevice().getUserInfos());
        validateNonSystemFullUser(mFromUserId, userInfos);
        mToUserId = prepareTargetUser(mToUserId, userInfos);

        if (mFromUserId == mToUserId) {
            throw new ConfigurationException("from-user-id and to-user-id cannot be the same.");
        }
    }

    /**
     * Prepares and resolves the target user ID for the user switch CUJ.
     *
     * <p>Subclasses must override this method to customize how the target user is discovered,
     * created, or validated (e.g., finding an existing secondary user, creating a new guest user,
     * or creating a new secondary user) and return its user ID.
     *
     * @param toUserId The target user ID requested via option, or -1 if unspecified.
     * @param userInfos Map of user IDs to UserInfo objects for the device users.
     * @throws ConfigurationException If the requested target user configuration is invalid.
     * @return The target user ID to switch to.
     * @throws DeviceNotAvailableException If communicating with the device fails.
     */
    protected abstract int prepareTargetUser(int toUserId, Map<Integer, UserInfo> userInfos)
            throws DeviceNotAvailableException, ConfigurationException;

    @Override
    public void cleanUp() throws DeviceNotAvailableException {
        try {
            if (getDevice().getCurrentUser() != mInitialUserId) {
                CLog.i("Cleaning up, returning to initial user %d", mInitialUserId);
                getDevice().switchUser(mInitialUserId);
            }
        } finally {
            if (mCreatedUserId != -1) {
                CLog.i("Removing temporary user %d", mCreatedUserId);
                if (!getDevice().removeUser(mCreatedUserId)) {
                    CLog.w("Failed to remove temporary user %d", mCreatedUserId);
                }
            }
        }
    }

    /**
     * Validates that the target user ID exists and is neither a system (0) nor guest user.
     *
     * @param userId The ID of the user to validate.
     * @param userInfos Map of user IDs to UserInfo objects for the device users.
     * @throws ConfigurationException If the specified user ID does not exist on the device, or is a
     *     system or guest user.
     */
    protected void validateNonSystemFullUser(int userId, Map<Integer, UserInfo> userInfos)
            throws ConfigurationException {
        UserInfo userInfo = userInfos.get(userId);
        if (userInfo == null) {
            throw new IllegalArgumentException(
                    "Specified user " + userId + " does not exist on device.");
        }
        if (userInfo.isSystem() || userInfo.isGuest()) {
            String userType = userInfo.isSystem() ? "system" : "guest";
            throw new ConfigurationException(
                    String.format(
                            "User %d is a %s user. User switching tests do not support %s users.",
                            userId, userType, userType));
        }
    }

    /**
     * Skips the setup wizard for a user by setting the secure setting user_setup_complete to 1.
     *
     * @param userId The ID of the user whose setup wizard should be skipped.
     * @throws DeviceNotAvailableException If communicating with the device fails.
     */
    protected void skipSetupWizard(int userId) throws DeviceNotAvailableException {
        getDevice().setSetting(userId, "secure", "user_setup_complete", "1");
    }

    /**
     * Polls ActivityTaskManager logcat messages until the target package reports Displayed for the
     * specific user within the remaining timeout.
     *
     * @param device The device under test.
     * @param packageName The package to wait for before considering the UI settled.
     * @param userId The ID of the user the package is launching for.
     * @param timeoutMs Maximum duration in milliseconds to poll for target package stability.
     * @throws DeviceNotAvailableException If connection to the device is lost.
     * @throws IllegalStateException If the target package is not displayed within the timeout.
     */
    protected void waitUntilPackageDisplayed(
            ITestDevice device, String packageName, int userId, long timeoutMs)
            throws DeviceNotAvailableException {
        boolean packageIsDisplayed =
                pollCondition(
                        () -> {
                            // TODO(b/548026617): Replace polling with host-side LogcatHelper.
                            String logs =
                                    device.executeShellCommand(
                                            String.format(
                                                    "logcat -d -e 'Displayed %s.*for user %d'"
                                                            + " -s ActivityTaskManager:I",
                                                    packageName, userId));
                            return logs != null && !logs.trim().isEmpty();
                        },
                        timeoutMs);

        if (!packageIsDisplayed) {
            throw new IllegalStateException(
                    String.format(
                            "Target package %s was not displayed for user %d within timeout.",
                            packageName, userId));
        }
        CLog.i("Target package %s is displayed for user %d.", packageName, userId);
    }

    /**
     * Polls the device state until the specified user's state becomes RUNNING_UNLOCKED.
     *
     * @param device The device under test.
     * @param userId The ID of the user to verify unlock status for.
     * @throws DeviceNotAvailableException If connection to the device is lost.
     * @throws IllegalStateException If the user does not unlock within the timeout.
     */
    protected void waitUntilUserUnlocked(ITestDevice device, int userId, long timeoutMs)
            throws DeviceNotAvailableException {
        boolean isUnlocked =
                pollCondition(
                        () -> {
                            String state =
                                    device.executeShellCommand(
                                            "am get-started-user-state " + userId);
                            return state != null && state.contains("RUNNING_UNLOCKED");
                        },
                        timeoutMs);

        if (!isUnlocked) {
            throw new IllegalStateException(
                    String.format("User %d did not unlock within timeout.", userId));
        }
    }

    /**
     * Switches to the target user and waits for the user switch to fully settle.
     *
     * @param userId The ID of the user to switch to.
     * @throws DeviceNotAvailableException If the device becomes unresponsive.
     */
    protected void switchUser(int userId) throws DeviceNotAvailableException {
        getDevice().clearLogcat();
        getDevice().switchUser(userId);
        waitUntilUserSwitchSettled(getDevice(), userId);
    }

    private void waitUntilUserSwitchSettled(ITestDevice device, int userId)
            throws DeviceNotAvailableException {
        long startTime = System.currentTimeMillis();

        waitUntilUserUnlocked(device, userId, mUserSwitchTimeoutMs);

        long remainingTimeoutMs = mUserSwitchTimeoutMs - (System.currentTimeMillis() - startTime);
        waitUntilPackageDisplayed(device, mTargetPackage, userId, remainingTimeoutMs);

        device.executeShellCommand("am wait-for-broadcast-idle");
    }

    private boolean pollCondition(Callable<Boolean> condition, long timeoutMs)
            throws DeviceNotAvailableException {
        try {
            return PollingCheck.check(
                    PollingCheck.DEFAULT_CLOCK, POLLING_INTERVAL_MS, timeoutMs, condition);
        } catch (DeviceNotAvailableException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
