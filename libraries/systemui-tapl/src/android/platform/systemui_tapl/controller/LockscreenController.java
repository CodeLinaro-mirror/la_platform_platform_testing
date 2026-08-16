/*
 * Copyright (C) 2024 The Android Open Source Project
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

package android.platform.systemui_tapl.controller;

import static android.content.Context.KEYGUARD_SERVICE;
import static android.platform.helpers.LockscreenUtils.LockscreenType.NONE;
import static android.platform.helpers.LockscreenUtils.LockscreenType.PASSWORD;
import static android.platform.helpers.LockscreenUtils.LockscreenType.PATTERN;
import static android.platform.helpers.LockscreenUtils.LockscreenType.PIN;
import static android.platform.helpers.LockscreenUtils.LockscreenType.SWIPE;
import static android.platform.uiautomatorhelpers.DeviceHelpers.getContext;
import static android.platform.uiautomatorhelpers.DeviceHelpers.getUiDevice;
import static android.platform.uiautomatorhelpers.WaitUtils.waitForValueToSettle;

import static com.google.common.truth.Truth.assertThat;

import android.app.KeyguardManager;
import android.content.ContentResolver;
import android.hardware.display.AmbientDisplayConfiguration;
import android.hardware.display.DisplayManager;
import android.os.RemoteException;
import android.os.Trace;
import android.platform.helpers.LockscreenUtils;
import android.provider.Settings;
import android.view.Display;

import org.junit.Assume;

import java.io.IOException;
import java.time.Duration;

/** Controller for manipulating lockscreen states. */
public class LockscreenController {
    private static final int SLEEP_INTERVAL_MS = 500;

    // Both commands below make sure that broadcast receiver will receive the action if the current
    // user is different than System.
    private static final String FACE_WAKE_FAKE_COMMAND =
            "am broadcast -a com.android.systemui.latency.ACTION_FACE_WAKE --user 0";
    private static final String FINGERPRINT_WAKE_FAKE_COMMAND =
            "am broadcast -a com.android.systemui.latency.ACTION_FINGERPRINT_WAKE --user 0";

    private final DisplayManager mDisplayManager =
            getContext().getSystemService(DisplayManager.class);

    /** Returns an instance of LockscreenController. */
    public static LockscreenController get() {
        return new LockscreenController();
    }

    public static final String FALLBACK_PIN = "1234";

    private LockscreenController() {}

    /**
     * Enables unlocking via swipe if supported by this devices. Otherwise it sets a fallback PIN.
     * Use clearUnlockSwipeWithFallbackPin to clean up the screen lock to make sure that the PIN is
     * properly reset after the test.
     *
     * @return true if a lockscreen was set up.
     */
    public boolean setUnlockSwipeWithFallbackPin() {
        boolean swipeSupported = setUnlockSwipe();
        if (!swipeSupported) {
            setLockscreenPin(FALLBACK_PIN);
        }
        return true;
    }

    /** Clears the fallback PIN if it exists and restores no-lockscreen mode. */
    public void clearUnlockSwipeWithFallbackPin() {
        if (isDeviceSecure()) {
            clearLockCredentials(FALLBACK_PIN);
        }
        setNoLockScreenMode();
    }

    /**
     * Enables unlocking via swipe (if supported by this device).
     *
     * @return whether the given Swipe lock type is supported by this device.
     */
    public boolean setUnlockSwipe() {
        return LockscreenUtils.setLockscreen(
                /* lockscreenType= */ SWIPE, /* lockscreenCode= */ "", /* expectedResult= */ false);
    }

    /** Enables no-lockscreen mode. */
    public void setNoLockScreenMode() {
        LockscreenUtils.setLockscreen(
                /* lockscreenType= */ NONE, /* lockscreenCode= */ "", /* expectedResult= */ false);
    }

    /** Enables pin unlock. */
    public void setLockscreenPin(String pin) {
        LockscreenUtils.setLockscreen(
                /* lockscreenType= */ PIN, /* lockscreenCode= */ pin, /* expectedResult= */ true);
    }

    /** Enables password unlock. */
    public void setLockscreenPassword(String password) {
        LockscreenUtils.setLockscreen(
                /* lockscreenType= */ PASSWORD,
                /* lockscreenCode= */ password,
                /* expectedResult= */ true);
    }

    /** Enables pattern unlock. */
    public void setLockscreenPattern(String pattern) {
        LockscreenUtils.setLockscreen(
                /* lockscreenType= */ PATTERN,
                /* lockscreenCode= */ pattern,
                /* expectedResult= */ true);
    }

    /**
     * Enables or disables always-on display.
     *
     * @param enableAod Enable AOD?
     * @return whether AOD was enabled.
     */
    public boolean setAodEnabled(boolean enableAod) {
        return setSecureSetting(
                Settings.Secure.DOZE_ALWAYS_ON, enableAod, false);
    }

    /**
     * Enables or disables glanceable hub.
     *
     * @param enableHub Whether to enable glanceable hub?
     * @return whether the hub was previously enabled before calling this method.
     */
    public boolean setGlanceableHubEnabled(boolean enableHub) {
        return setSecureSetting(
                Settings.Secure.GLANCEABLE_HUB_ENABLED, enableHub, true);
    }

    private boolean setSecureSetting(String key, boolean value, boolean defaultValue) {
        final int previousValue = setSecureIntSetting(key, value ? 1 : 0, defaultValue ? 1 : 0);
        return previousValue == 1;
    }

    /** Sets lock screen lock after timeout setting in secure settings. */
    public int setLockScreenTimeout(int timeoutMs) {
        return setSecureIntSetting(Settings.Secure.LOCK_SCREEN_LOCK_AFTER_TIMEOUT, timeoutMs, 5000);
    }

    private int setSecureIntSetting(String key, int value, int defaultValue) {
        final ContentResolver contentResolver = getContext().getContentResolver();
        final int previousValue = Settings.Secure.getInt(contentResolver, key, defaultValue);

        if (value != previousValue) {
            assertThat(Settings.Secure.putInt(contentResolver, key, value)).isTrue();
        }

        return previousValue;
    }

    /** Turns screen off by going to sleep. */
    public void turnScreenOff() {
        Trace.beginSection("LockscreenController#turnScreenOff");
        try {
            getUiDevice().sleep();
            if (isScreenOn()) {
                waitForValueToSettle(
                        "Screen didn't turn off",
                        Duration.ofMillis(SLEEP_INTERVAL_MS),
                        () -> !isScreenOn());
            }
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        } finally {
            Trace.endSection();
        }
    }

    /** Turns screen on by waking up from sleep. */
    public void turnScreenOn() {
        Trace.beginSection("LockscreenController#turnScreenOn");
        try {
            try {
                getUiDevice().wakeUp();
                if (!isScreenOn()) {
                    waitForValueToSettle(
                            "Screen is not on",
                            Duration.ofMillis(SLEEP_INTERVAL_MS),
                            () -> isScreenOn());
                }
            } catch (RemoteException e) {
                throw new RuntimeException(e);
            }
        } finally {
            Trace.endSection();
        }
    }

    private boolean isScreenOn() {
        Display defaultDisplay = mDisplayManager.getDisplay(Display.DEFAULT_DISPLAY);
        int state = defaultDisplay.getCommittedState();
        if (state == Display.STATE_UNKNOWN) {
            try {
                return getUiDevice().isScreenOn();
            } catch (RemoteException e) {
                throw new RuntimeException(e);
            }
        } else {
            return state == Display.STATE_ON || state == Display.STATE_ON_SUSPEND;
        }
    }

    /** Goes to the Locked screen page. */
    public void lockScreen() {
        LockscreenUtils.goToLockScreen();
    }

    /**
     * Clears the lock credentials.
     *
     * @param currentLockscreenCode old code which is currently set.
     */
    public void clearLockCredentials(String currentLockscreenCode) {
        LockscreenUtils.resetLockscreen(currentLockscreenCode);
    }

    /** Fake face unlock. */
    public void fakeFaceUnlock() {
        try {
            getUiDevice().executeShellCommand(FACE_WAKE_FAKE_COMMAND);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Fake fingerprint unlock. */
    public void fakeFingerprintUnlock() {
        try {
            getUiDevice().executeShellCommand(FINGERPRINT_WAKE_FAKE_COMMAND);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static KeyguardManager getKeyguardManager() {
        return (KeyguardManager) getContext().getSystemService(KEYGUARD_SERVICE);
    }

    /** Checks whether the device supports AlwaysOnDisplay feature. */
    public static void skipIfDeviceDoesNotSupportAod() {
        AmbientDisplayConfiguration config = new AmbientDisplayConfiguration(getContext());
        Assume.assumeTrue(
                "Device dose not support AOD, skipped test.",
                config.alwaysOnAvailable() || getUiDevice().getProductName().startsWith("cf_x86"));
    }

    /**
     * Returns whether the device is currently locked and requires a PIN, pattern or password to
     * unlock. See [KeyguardManager.isDeviceLocked].
     */
    public boolean isDeviceLocked() {
        return getKeyguardManager().isDeviceLocked();
    }

    /**
     * Returns whether the device is currently secured by a PIN, pattern or password. See
     * [KeyguardManager.isDeviceSecure].
     */
    public boolean isDeviceSecure() {
        return getKeyguardManager().isDeviceSecure();
    }

    /**
     * Returns whether the keyguard is currently locked. See [KeyguardManager.isKeyguardLocked].
     * Experimental.
     */
    public boolean isKeyguardLocked() {
        return getKeyguardManager().isKeyguardLocked();
    }
}
