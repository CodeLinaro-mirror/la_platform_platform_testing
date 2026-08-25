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

package android.platform.systemui_tapl.ui;

import static android.platform.systemui_tapl.utils.DeviceUtils.LONG_WAIT;
import static android.platform.systemui_tapl.utils.DeviceUtils.SHORT_WAIT;
import static android.platform.systemui_tapl.utils.DeviceUtils.sysuiDescContainsSelector;
import static android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector;
import static android.platform.test.util.HealthTestingUtils.waitForValueCatchingStaleObjectExceptions;
import static android.platform.uiautomatorhelpers.DeviceHelpers.getUiDevice;
import static android.platform.uiautomatorhelpers.WaitUtils.ensureThat;

import static com.android.settingslib.flags.Flags.newStatusBarIcons;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import static org.junit.Assume.assumeFalse;

import android.annotation.Nullable;
import android.app.Flags;
import android.graphics.Rect;
import android.platform.systemui_tapl.controller.NotificationController;
import android.platform.uiautomatorhelpers.DeviceHelpers;
import android.platform.uiautomatorhelpers.WaitUtils;

import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.SearchCondition;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** System UI test automation object representing status bar. */
public class StatusBar {

    private static final BySelector PERCENTAGE_SELECTOR = By.text(Pattern.compile("\\d+%"));
    // Matches a 12h or 24h time format, allowing optional trailing characters (e.g. date info in
    // merged chips).
    private static final Pattern REGEX_TIME_PATTERN =
            Pattern.compile("^(?:[01]?\\d|2[0-3]):[0-5]\\d.*");
    private static final String BATTERY_ID = "battery";
    static final String BATTERY_LEVEL_TEXT_ID = "battery_percentage_view";
    static final String CLOCK_ID = "clock";
    private static final String NOTIFICATION_ICON_CONTAINER_ID = "notificationIcons";
    private static final String NOTIFICATION_LIGHTS_OUT_DOT_ICON = "notification_lights_out";
    private static final String UI_SYSTEM_ICONS_ID = "system_icons";
    private static final String DATE_ID = "date";
    static final String STATUS_ICON_CONTAINER_ID = "statusIcons";
    private static final String ALARM_ICON_DESC_PREFIX_STRING = "Alarm";
    private static final String AIRPLANE_MODE_ICON_DESC = "Airplane mode.";
    private static final String DATA_SAVER_ICON_DESC = "Data Saver is on";
    // https://hsv.googleplex.com/6227911158792192?node=18
    static final String DOCK_DEFEND_ICON_SUFFIX_STRING = "charging paused for battery protection";
    static final String DND_ICON_DESC = "Do Not Disturb";
    private static final String WIFI_ICON_ID = "wifi_combo";
    // Corresponds with OngoingActivityChip.STATUS_BAR_CHIP_CONTENT_ID
    private static final String STATUS_BAR_CHIP_CONTENT_ID = "ongoing_activity_chip_content";
    // Corresponds to ScreenRecordChipViewModel.KEY
    private static final String SCREEN_RECORDING_CHIP_ID = "ScreenRecord";
    private static final String PRIVACY_CHIP_ID = "privacy_chip";
    static final String SCREEN_RECORD_DESC_STRING = "Recording screen";
    static final String SILENT_ICON_DESC_PREFIX_STRING = "Ringer silent";
    static final String VIBRATE_ICON_DESC_PREFIX_STRING = "Ringer vibrate";
    private final List<String> mStatusBarViewIds =
            List.of(DATE_ID, CLOCK_ID, WIFI_ICON_ID, BATTERY_ID, BATTERY_LEVEL_TEXT_ID);
    private final int mDisplayId;

    StatusBar(int displayId) {
        mDisplayId = displayId;
        verifyClockIsVisible();
    }

    /**
     * Represents the status bar mode. The values correspond to the {@code StatusBarMode} enum in
     * frameworks/base/packages/SystemUI/src/com/android/systemui/statusbar/data/model/StatusBarMode.kt.
     */
    // LINT.IfChange
    public enum StatusBarMode {
        LIGHTS_OUT,
        LIGHTS_OUT_TRANSPARENT,
        OPAQUE_DARK,
        OPAQUE_LIGHT,
        SEMI_TRANSPARENT,
        TRANSPARENT
    }
    // LINT.ThenChange(frameworks/base/packages/SystemUI/src/com/android/systemui/statusbar/data/model/StatusBarMode.kt)

    private BySelector statusBarSelector(String resourceId) {
        return sysuiResSelector(resourceId, mDisplayId);
    }

    private BySelector statusBarDescContainsSelector(String contentDescription) {
        return sysuiDescContainsSelector(contentDescription, mDisplayId);
    }

    /**
     * Posts a specified number of notifications and then waits for a condition on the notification
     * icon count to be met.
     *
     * @return The final notification icon count observed when the {@code countCondition} was met.
     */
    public int postNotificationsAndAssertOnIconCount(
            int notificationCount, Predicate<Integer> countCondition) {
        final NotificationController controller = NotificationController.get();
        int initialNotificationCount = getNotificationIconCount();
        controller.postNotifications(notificationCount, true /* isMessaging */);

        final int[] newNotificationCount = {0};
        WaitUtils.ensureThat(
                "Notification icon count didn't update as expected, initial count: "
                        + initialNotificationCount
                        + ", new count: "
                        + newNotificationCount[0],
                () -> {
                    newNotificationCount[0] = getNotificationIconCount();
                    return countCondition.test(newNotificationCount[0]);
                });

        return newNotificationCount[0];
    }

    private static List<UiObject2> getNotificationIconsObjects(int displayId) {
        // As the container for notifications can change between the moment we get it and we get its
        // children, we retry several times in case of failure. This aims at reducing flakiness.
        return waitForValueCatchingStaleObjectExceptions(
                () -> "Failed to get status bar icons.",
                () -> {
                    UiObject2 container =
                            getUiDevice()
                                    .wait(
                                            Until.findObject(
                                                    sysuiResSelector(
                                                            NOTIFICATION_ICON_CONTAINER_ID,
                                                            displayId)),
                                            10000);
                    return container != null ? container.getChildren() : Collections.emptyList();
                });
    }

    /** Returns the number of notification icons visible on the status bar. */
    public int getNotificationIconCount() {
        List<UiObject2> icons = getNotificationIconsObjects(mDisplayId);

        // 2 icons are never ellipsized, let's return them.
        if (icons.size() <= 2) {
            return icons.size();
        }

        // Notification icons don't change visibility when collapsed.
        // The same icon can represent either the notification and the ellipsis.
        //
        // For this reason, UiAutomator thinks the icons are always visible, when we're
        // actually stacking them up on top of each other and drawing transparent.
        //
        // Let's check for overlap instead of view visibility.
        int iconPadding =
                icons.get(1).getVisibleBounds().left - icons.get(0).getVisibleBounds().left;
        int lastIcon = icons.size() - 1;
        for (int i = 1; i < icons.size(); i++) {
            lastIcon = i;
            int padding =
                    icons.get(i).getVisibleBounds().left - icons.get(i - 1).getVisibleBounds().left;
            if (padding != iconPadding) {
                break;
            }
        }
        return lastIcon;
    }

    /** Verifies visibility of the battery percentage indicator. */
    public void verifyBatteryPercentageVisibility(boolean expectedVisible) {
        assumeFalse(newStatusBarIcons());
        UiObject2 batteryIndication = getBatteryIndication();
        assertThat(batteryIndication).isNotNull();

        if (expectedVisible) {
            assertThat(batteryIndication.wait(Until.hasObject(PERCENTAGE_SELECTOR), 10000))
                    .isTrue();
        } else {
            assertThat(batteryIndication.wait(Until.gone(PERCENTAGE_SELECTOR), 10000)).isTrue();
        }
    }

    public UiObject2 getBatteryIndication() {
        return DeviceHelpers.waitForObj(
                statusBarSelector(BATTERY_ID), LONG_WAIT, () -> "Battery should be visible.");
    }

    /** Assert that clock indicator is visible. */
    private void verifyClockIsVisible() {
        DeviceHelpers.waitForObj(
                By.displayId(mDisplayId).pkg("com.android.systemui").text(REGEX_TIME_PATTERN),
                LONG_WAIT,
                () -> "Clock should be visible.");
    }

    /** Assert that clock indicator is NOT visible. */
    public void verifyClockIsNotVisible() {
        assertWithMessage("StatusBar clock is visible")
                .that(
                        getUiDevice()
                                .wait(
                                        Until.gone(statusBarSelector(CLOCK_ID)),
                                        LONG_WAIT.toMillis()))
                .isTrue();
    }

    /** Assert that the lights out notification dot is visible. */
    public void verifyLightsOutDotIsVisible() {
        SearchCondition<Boolean> searchCondition =
                Until.hasObject(statusBarSelector(NOTIFICATION_LIGHTS_OUT_DOT_ICON));
        assertThat(getUiDevice().wait(searchCondition, LONG_WAIT.toMillis())).isTrue();
    }

    /** Assert that the lights out notification dot is NOT visible. */
    public void verifyLightsOutDotIsNotVisible() {
        SearchCondition<Boolean> searchCondition =
                Until.gone(statusBarSelector(NOTIFICATION_LIGHTS_OUT_DOT_ICON));
        assertThat(getUiDevice().wait(searchCondition, LONG_WAIT.toMillis())).isTrue();
    }

    /** Returns the visible user switcher chip, or fails if it's not visible. */
    public UserSwitcherChip getUserSwitcherChip() {
        return new UserSwitcherChip();
    }

    /** Gets the icons object on the right hand side StatusBar. This is for screenshot test. */
    public Rect getBoundsOfRightHandSideStatusBarIconsForScreenshot() {
        return DeviceHelpers.INSTANCE
                .waitForObj(
                        /* UiDevice= */ getUiDevice(),
                        /* selector= */ statusBarSelector(STATUS_ICON_CONTAINER_ID),
                        /* timeout= */ SHORT_WAIT,
                        /* errorProvider= */ () ->
                                "StatusBar icons are not found on the right hand side.")
                .getVisibleBounds();
    }

    /** Returns the visible bounds of the status bar. */
    private Rect getVisibleBounds() {
        return DeviceHelpers.INSTANCE
                .waitForObj(
                        /* UiDevice= */ getUiDevice(),
                        /* selector= */ statusBarSelector("status_bar"),
                        /* timeout= */ SHORT_WAIT,
                        /* errorProvider= */ () -> "Status bar not found.")
                .getVisibleBounds();
    }

    /**
     * Verifies that the status bar is dark opaque.
     *
     * @param message message to prepend to the assertion failure reason.
     */
    public void verifyIsDarkOpaque(String message) {
        ensureThat(
                message + ": Status bar mode should become OPAQUE_DARK",
                () -> getStatusBarMode() == StatusBarMode.OPAQUE_DARK);

        ensureThat(
                message + ": Status bar center should be black",
                () -> {
                    Rect bounds = getVisibleBounds();
                    android.graphics.Bitmap bitmap = getUiDevice().takeScreenshot();
                    if (bitmap == null) {
                        android.util.Log.e("StatusBar", "Failed to get the bitmap");
                        return false;
                    }

                    return bitmap.getPixel(bounds.centerX(), bounds.centerY())
                            == android.graphics.Color.BLACK;
                });
    }

    /** Assert that alarm icon is visible. */
    public void verifyAlarmIconIsVisible() {
        DeviceHelpers.waitForObj(
                By.pkg("com.android.systemui")
                        .descContains(ALARM_ICON_DESC_PREFIX_STRING),
                SHORT_WAIT,
                () -> "Alarm icon should be visible.");
    }

    /** Assert that airplane mode icon is visible. */
    public void verifyAirplaneModeIconIsVisible() {
        assertThat(
                        getUiDevice()
                                .wait(
                                        Until.hasObject(
                                                statusBarSelector(UI_SYSTEM_ICONS_ID)
                                                        .hasDescendant(
                                                                By.desc(AIRPLANE_MODE_ICON_DESC))),
                                        SHORT_WAIT.toMillis()))
                .isTrue();
    }

    /** Assert that data saver icon is visible. */
    public void verifyDataSaverIconIsVisible() {
        assertThat(
                        getUiDevice()
                                .wait(
                                        Until.hasObject(
                                                statusBarSelector(UI_SYSTEM_ICONS_ID)
                                                        .hasDescendant(
                                                                By.desc(DATA_SAVER_ICON_DESC))),
                                        SHORT_WAIT.toMillis()))
                .isTrue();
    }

    /** Assert that dock defend icon is visible. */
    public void verifyDockDefendIconIsVisible() {
        assertWithMessage("Dock Defend icon should be visible in status bar.")
                .that(
                        getUiDevice()
                                .wait(
                                        Until.hasObject(
                                                statusBarSelector(UI_SYSTEM_ICONS_ID)
                                                        .hasDescendant(
                                                                statusBarDescContainsSelector(
                                                                        DOCK_DEFEND_ICON_SUFFIX_STRING))),
                                        SHORT_WAIT.toMillis()))
                .isTrue();
    }

    /** Asserts that user switcher chip is invisible. */
    public void assertUserSwitcherChipIsInvisible() {
        DeviceHelpers.INSTANCE.assertInvisible(
                statusBarSelector(UserSwitcherChip.USER_SWITCHER_CONTAINER_ID),
                SHORT_WAIT,
                () -> "User switcher chip should be invisible in status bar.");
    }

    /** Returns the clock time value on StatusBar. Experimental. */
    public UiObject2 getClock() {
        return DeviceHelpers.INSTANCE.waitForObj(
                /* UiDevice= */ getUiDevice(),
                /* selector= */ By.pkg("com.android.systemui").text(REGEX_TIME_PATTERN),
                /* timeout= */ SHORT_WAIT,
                /* errorProvider= */ () -> "Clock not found.");
    }

    public String getClockTime() {
        return getClock().getText();
    }

    /** Returns items in the StatusBar like clock, connectivity, battery indicators, etc. */
    public List<StatusBarItem> getStatusBarItems() {
        final List<StatusBarItem> statusBarItems = new ArrayList<>();
        mStatusBarViewIds.forEach(
                viewId -> {
                    UiObject2 viewUiObject =
                            DeviceHelpers.INSTANCE.waitForNullableObj(
                                    statusBarSelector(viewId), SHORT_WAIT);
                    if (viewUiObject != null) {
                        statusBarItems.add(new StatusBarItem(viewId, viewUiObject));
                    }
                });
        return statusBarItems;
    }

    /** Assert that DND icon is visible. */
    public void verifyDndIconIsVisible() {
        assertWithMessage("DND icon should be visible in status bar.")
                .that(
                        getUiDevice()
                                .wait(
                                        Until.hasObject(
                                                statusBarSelector(UI_SYSTEM_ICONS_ID)
                                                        .hasDescendant(
                                                                statusBarDescContainsSelector(
                                                                        DND_ICON_DESC))),
                                        LONG_WAIT.toMillis()))
                .isTrue();
    }

    /** Returns the value of the battery level on StatusBar. Experimental. */
    public String getBatteryLevel() {
        UiObject2 batteryPercentage =
                waitForStatusBarChildView(BATTERY_LEVEL_TEXT_ID, "Battery percentage not found.",
                        LONG_WAIT);
        return batteryPercentage.getText();
    }

    public UiObject2 getNotificationIconContainer() {
        return waitForStatusBarChildView(NOTIFICATION_ICON_CONTAINER_ID,
                "The notification icon is not found on the status bar.");
    }

    public UiObject2 getStatusIconContainer() {
        return waitForStatusBarChildView(STATUS_ICON_CONTAINER_ID,
                "The status icon is not found on the status bar.");
    }

    /** Assert that WiFi icon is visible. Experimental. */
    public void verifyWifiIconIsVisible() {
        DeviceHelpers.INSTANCE.assertVisible(
                statusBarSelector(UI_SYSTEM_ICONS_ID)
                        .hasDescendant(statusBarSelector(WIFI_ICON_ID)),
                LONG_WAIT,
                () -> "WiFi icon should be visible in status bar.");
    }

    /** Assert that silent icon is visible. */
    public void verifySilentIconIsVisible() {
        DeviceHelpers.INSTANCE.assertVisible(
                statusBarSelector(UI_SYSTEM_ICONS_ID)
                        .hasDescendant(
                                statusBarDescContainsSelector(SILENT_ICON_DESC_PREFIX_STRING)),
                LONG_WAIT,
                () -> "Silent icon should be visible in status bar.");
    }

    /** Assert that the screen record chip is visible. */
    public void verifyScreenRecordChipIsVisible() {
        DeviceHelpers.INSTANCE.assertVisible(
                statusBarSelector(SCREEN_RECORDING_CHIP_ID)
                        .hasDescendant(statusBarDescContainsSelector(SCREEN_RECORD_DESC_STRING)),
                LONG_WAIT,
                () -> "Recording chip should be visible in status bar.");
    }

    /**
     * Verifies that the status bar is showing a chip for the given notification.
     *
     * @param text If present & non-empty, verifies the given text is shown inside the chip. If
     *     present & empty, verifies the chip is not showing any text. if null, doesn't verify
     *     anything about text inside the chip.
     */
    public void verifyNotificationChipIsVisible(String notificationKey, @Nullable String text) {
        DeviceHelpers.INSTANCE.assertVisible(
                statusBarSelector(notificationKey),
                LONG_WAIT,
                () -> "Notification chip " + notificationKey + " should be visible in status bar.");

        if (text == null) {
            return;
        }

        if (Flags.statusBarHeadline()) {
            BySelector chipTextSelector =
                    By.text(text).hasAncestor(statusBarSelector(notificationKey));
            if (!text.isEmpty()) {
                DeviceHelpers.INSTANCE.assertVisible(
                        /* selector= */ chipTextSelector,
                        /* timeout= */ LONG_WAIT,
                        /* errorProvider= */ () -> "Chip text not found.");
            } else {
                DeviceHelpers.INSTANCE.assertVisibility(
                        /* selector= */ chipTextSelector,
                        /* visible= */ false,
                        /* timeout= */ LONG_WAIT,
                        /* errorProvider= */ () ->
                                "StatusBar chip is showing text when it shouldn't be");
            }
        } else {
            BySelector chipTextSelector = statusBarSelector(STATUS_BAR_CHIP_CONTENT_ID);
            if (!text.isEmpty()) {
                UiObject2 chipText =
                        DeviceHelpers.INSTANCE.waitForObj(
                                /* UiDevice= */ getUiDevice(),
                                /* selector= */ chipTextSelector,
                                /* timeout= */ LONG_WAIT,
                                /* errorProvider= */ () -> "Chip text not found.");
                assertWithMessage("Status bar chip text should be " + text)
                        .that(chipText.getText())
                        .isEqualTo(text);
            } else {
                DeviceHelpers.INSTANCE.assertInvisible(
                        chipTextSelector,
                        LONG_WAIT,
                        () -> "StatusBar chip is showing text when it shouldn't be");
            }
        }
    }

    /** Clicks the chip in the status bar associated with the given notification. */
    public void clickNotificationChip(String notificationKey) {
        verifyNotificationChipIsVisible(notificationKey, /* text= */ null);
        DeviceHelpers.waitForObj(statusBarSelector(notificationKey)).click();
    }

    /** Assert that the privacy chip is visible. */
    public void verifyPrivacyChipIsVisible() {
        DeviceHelpers.INSTANCE.assertVisible(
                statusBarSelector(PRIVACY_CHIP_ID),
                LONG_WAIT,
                () -> "Privacy chip should be visible in status bar.");
    }

    /** Returns the DateTime chip on StatusBar. */
    public UiObject2 getDateTimeChip() {
        return DeviceHelpers.INSTANCE.waitForObj(
                /* UiDevice= */ getUiDevice(),
                /* selector= */ statusBarSelector("dateTimeChip"),
                /* timeout= */ SHORT_WAIT,
                /* errorProvider= */ () -> "DateTime chip not found.");
    }

    /** Clicks the DateTime chip in the status bar and returns the CalendarPopup. */
    public CalendarPopup showCalendarPopup() {
        getDateTimeChip().click();
        return new CalendarPopup(mDisplayId);
    }

    /** Assert there is at least one status icon visible. */
    public void verifyAtLeastOneStatusIconIsVisible() {
        UiObject2 statusBar = DeviceHelpers.waitForObj(statusBarSelector(STATUS_ICON_CONTAINER_ID));
        assertWithMessage("Status bar should have at least one icon visible")
                .that(statusBar.getChildCount())
                .isGreaterThan(0);
    }

    /** Verifies visibility of the vibrate icon. */
    public void assertVibrateIconVisibility(boolean visible) {
        DeviceHelpers.INSTANCE.assertVisibility(
                /* UiDevice= */ getUiDevice(),
                /* selector= */ statusBarSelector(UI_SYSTEM_ICONS_ID)
                        .hasDescendant(
                                statusBarDescContainsSelector(VIBRATE_ICON_DESC_PREFIX_STRING)),
                /* visible= */ visible,
                /* timeout= */ LONG_WAIT);
    }

    /**
     * Fails when {@link #getNotificationIconCount()} doesn't become the expected value within a
     * timeout.
     */
    public void assertNotificationIconCount(int expected) {
        ensureThat(
                "Visible StatusBar icon count should be " + expected,
                () -> getNotificationIconCount() == expected);
    }

    /** Returns the current status bar mode. The status bar mode info comes from the dump info. */
    public StatusBarMode getStatusBarMode() {
        String cmd =
                "dumpsys activity service com.android.systemui/.SystemUIService "
                        + "StatusBarModePerDisplayRepository(displayId="
                        + mDisplayId
                        + ")";

        try {
            String result = getUiDevice().executeShellCommand(cmd);
            String[] lines = result.split("\n");
            for (String line : lines) {
                if (line.contains("statusBarMode:")) {
                    String modeStr =
                            line.substring(
                                            line.indexOf("statusBarMode:")
                                                    + "statusBarMode:".length())
                                    .trim();
                    return StatusBarMode.valueOf(modeStr);
                }
            }

            throw new IllegalStateException(
                    "Could not find statusBarMode in dump output: " + result);
        } catch (java.io.IOException e) {
            throw new RuntimeException("Failed to execute dumpsys command", e);
        }
    }

    private UiObject2 waitForStatusBarChildView(String viewId, String errorMessage) {
        return waitForStatusBarChildView(viewId, errorMessage, SHORT_WAIT);
    }

    private UiObject2 waitForStatusBarChildView(String viewId, String errorMessage,
            Duration waitDuration) {
        return DeviceHelpers.INSTANCE
                .waitForObj(
                        /* UiDevice= */ getUiDevice(),
                        /* selector= */ statusBarSelector(viewId),
                        /* timeout= */ waitDuration,
                        /* errorProvider= */ () -> errorMessage);
    }
}
