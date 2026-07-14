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

package android.platform.systemui_tapl.ui

import android.content.Context
import android.graphics.Point
import android.os.SystemClock
import android.platform.helpers.ShadeUtils
import android.platform.systemui_tapl.ui.quicksettings.QuickQuickSettings
import android.platform.systemui_tapl.ui.quicksettings.QuickSettings
import android.platform.systemui_tapl.utils.DeviceUtils.LONG_WAIT
import android.platform.systemui_tapl.utils.DeviceUtils.settingsResSelector
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.test.scenario.tapl_common.Gestures
import android.platform.test.scenario.tapl_common.TaplUiDevice
import android.platform.test.scenario.tapl_common.TaplUiObject
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.betterSwipe
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.platform.uiautomatorhelpers.FLING_GESTURE_INTERPOLATOR
import android.view.Display.DEFAULT_DISPLAY
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowMetrics
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.android.app.tracing.traceSection
import com.android.launcher3.tapl.LauncherInstrumentation
import com.android.systemui.Flags
import com.google.common.truth.StandardSubjectBuilder
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.time.Duration
import kotlin.math.floor

/** System UI test automation object representing the notification shade. */
class NotificationShade
internal constructor(
    val displayId: Int = DEFAULT_DISPLAY,
    val displayContext: Context = Root.get(displayId).displayContext,
) {

    init {
        if (ShadeUtils.isSplitShadeConfig(displayContext)) {
            val qsBounds = quickSettingsContainer.visibleBounds
            val notificationBounds = notificationShadeScrollContainer.visibleBounds
            assertWithMessage(
                    "Quick settings container is not positioned left to notification stack scroller"
                )
                .that(qsBounds.right <= notificationBounds.left)
                .isTrue()
        }
    }

    /* fromLockscreen= */
    /** Returns the shade's notification stack. */
    val notificationStack: NotificationStack
        get() = NotificationStack(/* fromLockscreen= */ false)

    /**
     * Returns a SystemUI test object representing the Quick Quick Settings element in the
     * Notification Shade.
     */
    val quickQuickSettings: QuickQuickSettings
        get() = QuickQuickSettings()

    /** Check whether QuickSettings are expanded in the NotificationShade. */
    fun assertQuickSettingsExpanded() {
        assertWithMessage("QuickQuickSettings is visible")
            .waitUntilGone(QuickQuickSettings.qsContainerSelector(displayId))
    }

    /** Check whether QuickSettings are collapsed in the NotificationShade. */
    fun assertQuickSettingsCollapsed() {
        assertWithMessage("QuickQuickSettings not visible, shade is not collapsed")
            .waitUntilVisible(QuickQuickSettings.qsContainerSelector(displayId))
    }

    fun verifyIsEmpty() {
        assertWithMessage("Notification shade is not empty")
            .waitUntilVisible(sysuiResSelector(UI_EMPTY_SHADE_CONTENT_ID, displayId))
    }

    fun verifyIsNotEmpty() {
        assertWithMessage("Notification shade is empty")
            .waitUntilGone(sysuiResSelector(UI_EMPTY_SHADE_CONTENT_ID, displayId))
    }

    fun verifyIsShowingFooter() {
        assertWithMessage("Notification footer is invisible")
            .waitUntilVisible(sysuiResSelector(UI_SETTINGS_BUTTON_ID, displayId))
    }

    fun verifyIsNotShowingFooter() {
        assertWithMessage("Notification footer is visible")
            .waitUntilGone(sysuiResSelector(UI_SETTINGS_BUTTON_ID, displayId))
    }

    /** Click Manage button to open notification settings page. */
    fun openNotificationSettingsFromButton() {
        val settingsBtn = scrollAndFindButton("Notification settings")
        assertThat(settingsBtn).isNotNull()
        Gestures.click(settingsBtn!!, "Settings button")

        settingsResSelector("app_bar").assertVisible()
    }

    private fun scrollAndFindButton(desc: String): UiObject2? {
        var btn: UiObject2? = null
        for (i in 0 until SCROLL_TIMES) {
            btn = uiDevice.wait(Until.findObject(By.desc(desc)), LONG_WAIT.toMillis())
            if (btn != null) {
                break
            }
            flingDown()
        }
        return btn
    }

    /** Presses Clear All button. */
    fun clearAllNotifications() {
        scrollToBottom()
        val device = uiDevice
        sysuiResSelector(UI_EMPTY_SHADE_CONTENT_ID, displayId).assertInvisible {
            "Shade is empty; cannot clear all"
        }
        TaplUiDevice.waitForObject(
                sysuiResSelector(UI_CLEAR_ALL_BUTTON_ID, displayId),
                objectName = "Clear All button",
            )
            .click()
        waitForShadeToClose(displayId)
        Root.get(displayId).goHomeViaKeycode()
    }

    /**
     * Performs a fling gesture from the bottom towards the top of the shade, thereby scrolling it
     * down (or closing it where appropriate).
     */
    fun flingUp() {
        fling(Direction.UP)
    }

    /**
     * Performs a fling gesture from the top towards the bottom of the shade, thereby scrolling it
     * up (or opening the quick settings where appropriate).
     */
    fun flingDown() {
        fling(Direction.DOWN)
    }

    private fun fling(direction: Direction) {
        val notificationObject = notificationsStack ?: error("Notification stack is not visible")
        val notificationList = TaplUiObject(notificationObject, "Notification stack")
        val notificationListY: Int = notificationObject.visibleBounds.height()
        notificationList.setGestureMargin(floor(notificationListY * 0.2).toInt())
        notificationList.fling(direction, 1.0f)
        uiDevice.waitForIdle()
    }

    /** Scrolls the shade to the bottom. */
    fun scrollToBottom() {
        for (retries in 0 until Notification.MAX_FIND_BOTTOM_ATTEMPTS) {
            // Checks the notification list has scrolled to the bottom or not
            if (isShowingBottomOfShade) {
                notificationStack.assertShelfVisibility(/* visible= */ false)
                return
            }
            NotificationStack.scrollNotificationListOnce(Direction.DOWN)
        }
        throw AssertionError("Failed to find the bottom of the notification shade")
    }

    /** Closes the shade. */
    fun close() {
        try {
            closeWithShellCommand()
        } catch (e: Exception) {
            // if the shell command fails, use BetterSwipe
            closeWithSwipe()
        }
    }

    /** Closes the shade using "adb shell cmd statusbar collapse". */
    fun closeWithShellCommand() {
        if (Flags.sceneContainer()) {
            uiDevice.executeShellCommand("cmd statusbar collapse-instant")
        } else {
            uiDevice.executeShellCommand("cmd statusbar collapse")
        }
        waitForShadeToClose(displayId)
    }

    /** Closes the shade with a swipe. */
    fun closeWithSwipe() {
        val start: Point
        val end: Point
        if (Flags.sceneContainer()) {
            val bounds = notificationScrim.visibleBounds
            val x = bounds.centerX()
            val bottomMargin = bounds.height() / 5
            start = Point(x, bounds.bottom - bottomMargin)
            end = Point(x, bounds.top)
        } else {
            // Swipe in third quarter to avoid desktop windowing app handle interactions, and due to
            // the flexiglass notification shade not always being responsive on left side
            // (b/406203539)
            val x = uiDevice.getDisplayWidth(displayId) * 3 / 4
            start = Point(x, screenBottom)
            end = Point(x, 0)
        }
        betterSwipe(
            startX = start.x,
            startY = start.y,
            endX = end.x,
            endY = end.y,
            interpolator = FLING_GESTURE_INTERPOLATOR,
            displayId = displayId,
        )
        waitForShadeToClose(displayId)
    }

    /** Closes the shade with the back button. */
    fun closeWithBackButton() {
        LauncherInstrumentation().pressBack()
        waitForShadeToClose(displayId)
    }

    /** Closes the shade with keyboard shortcut (Meta + N). */
    fun closeWithKeyboardShortcut() {
        uiDevice.pressKeyCode(KeyEvent.KEYCODE_N, KeyEvent.META_META_ON)
        waitForShadeToClose(displayId)
    }

    private val quickSettingsContainer: UiObject2
        get() =
            waitForObj(
                sysuiResSelector(UI_QS_CONTAINER_ID, displayId),
                Duration.ofMillis(UI_RESPONSE_TIMEOUT_MSECS),
            ) {
                "Can't find qs container on display $displayId."
            }

    private val notificationScrim: UiObject2
        get() =
            waitForObj(
                sysuiResSelector(UI_NOTIFICATION_SCRIM, displayId),
                Duration.ofMillis(UI_RESPONSE_TIMEOUT_MSECS),
            ) {
                "Cannot find NotificationScrim on $displayId"
            }

    private val notificationShadeScrollContainer: UiObject2
        get() =
            waitForObj(
                sysuiResSelector(UI_SCROLLABLE_ELEMENT_ID, displayId),
                Duration.ofMillis(UI_RESPONSE_TIMEOUT_MSECS),
            ) {
                "Can't find notification shade scroll container on display $displayId."
            }

    // UiDevice#getDisplayHeight() excludes insets.
    private val screenBottom: Int
        get() {
            val mWindowMetrics: WindowMetrics =
                displayContext.getSystemService(WindowManager::class.java)!!.maximumWindowMetrics

            // UiDevice#getDisplayHeight() excludes insets.
            return mWindowMetrics.bounds.height() - 1
        }

    /** Scrolls the shade down. */
    fun scrollDown() {
        check(displayId == DEFAULT_DISPLAY) {
            "scrolling shade on external displays is not supported yet"
        }
        NotificationStack.scrollNotificationListOnce(Direction.DOWN)
    }

    /** Scrolls the shade up. */
    fun scrollUp() {
        NotificationStack.scrollNotificationListOnce(Direction.UP)
    }

    /**
     * Returns the type of the shade.
     *
     * This depends by the device characteristics (e.g. currently large screens in landscape has a
     * split shade, composed by two columns)
     */
    val type: NotificationShadeType
        get() {
            val stackBounds = getNotificationsStack(displayId)!!.visibleBounds
            val stackWidth = stackBounds.width()
            val displayWidth = uiDevice.getDisplayWidth(displayId)
            return if (stackWidth <= displayWidth / 2) NotificationShadeType.SPLIT
            else NotificationShadeType.NORMAL
        }

    /** Opens quick settings. */
    fun openQuickSettings(): QuickSettings {
        try {
            return openQuickSettingsWithShellCommand()
        } catch (e: Exception) {
            return openQuickSettingsWithSwipe()
        }
    }

    /** Opens quick settings. */
    fun openQuickSettingsWithShellCommand(): QuickSettings {
        uiDevice.executeShellCommand("cmd statusbar expand-settings")
        waitForObj(sysuiResSelector("quick_settings_panel", displayId))
        return QuickSettings(displayId)
    }

    /** Opens quick settings via swipe. */
    fun openQuickSettingsWithSwipe(): QuickSettings {
        val device = uiDevice
        // Swipe in the third quarter to avoid desktop windowing app handle interactions.
        val swipeXCoordinate = device.getDisplayWidth(displayId) * 3 / 4
        betterSwipe(
            startX = swipeXCoordinate,
            startY = 0,
            endX = swipeXCoordinate,
            endY = device.getDisplayHeight(displayId),
            displayId = displayId,
        )
        SystemClock.sleep(SHORT_TIMEOUT)
        return QuickSettings(displayId)
    }

    /** Returns Quick Settings (aka expanded Quick Settings) or fails if it's not visible. */
    val quickSettings: QuickSettings
        get() = QuickSettings(displayId)

    /**
     * Returns the visible UMO, or fails if it's not visible.
     *
     * **See:** [HSV](https://hsv.googleplex.com/5715413598994432?node=44)
     */
    val universalMediaObject: UniversalMediaObject
        get() = UniversalMediaObject()

    /**
     * Returns the QS header. Experimental.
     *
     * It provided both from here and from [QuickSettings] because there are slightly different
     * layouts when QS are expanded and collapsed.
     */
    val header: QSHeader
        get() = QSHeader()

    companion object {
        private const val WAIT_TIME = 10_000L
        private const val UI_EMPTY_SHADE_CONTENT_ID = "empty_shade_content"
        private const val UI_SETTINGS_BUTTON_ID = "settings_button"
        private const val UI_QS_CONTAINER_ID = "quick_settings_container"
        private const val UI_RESPONSE_TIMEOUT_MSECS: Long = 3000
        private const val UI_CLEAR_ALL_BUTTON_ID = "dismiss_text"
        private const val SHORT_TRANSITION_WAIT: Long = 1500
        private const val UI_NOTIFICATION_LIST_ID = "notification_stack_scroller"
        private const val UI_NOTIFICATION_SCRIM = "notifications_container"
        private const val SCROLL_TIMES = 3
        private const val SHORT_TIMEOUT: Long = 500
        const val NOTIFICATION_MAX_HIERARCHY_DEPTH = 4
        const val EXPANDABLE_NOTIFICATION_ROW = "expandableNotificationRow"
        const val SHELF_ID = "notificationShelf"
        const val SHELF_BG_ID = "backgroundNormal"
        const val UI_SCROLLABLE_ELEMENT_ID = "notification_stack_scroller"
        const val HEADER_EXPAND_BUTTON = "expand_button"

        @JvmStatic
        fun getNotificationsStack(displayId: Int = DEFAULT_DISPLAY): UiObject2? =
            uiDevice.wait(
                Until.findObject(sysuiResSelector(UI_NOTIFICATION_LIST_ID, displayId)),
                SHORT_TRANSITION_WAIT,
            )

        val notificationsStack: UiObject2?
            get() = getNotificationsStack(DEFAULT_DISPLAY)

        @JvmStatic
        fun isShowingBottomOfShade(displayId: Int = DEFAULT_DISPLAY): Boolean =
            isShowingEmptyShade(displayId) || isShowingFooter(displayId)

        val isShowingBottomOfShade: Boolean
            get() = isShowingBottomOfShade(DEFAULT_DISPLAY)

        @JvmStatic
        fun isShowingEmptyShade(displayId: Int = DEFAULT_DISPLAY): Boolean =
            uiDevice.hasObject(sysuiResSelector(UI_EMPTY_SHADE_CONTENT_ID, displayId))

        private val isShowingEmptyShade: Boolean
            get() = isShowingEmptyShade(DEFAULT_DISPLAY)

        @JvmStatic
        fun isShowingFooter(displayId: Int = DEFAULT_DISPLAY): Boolean =
            uiDevice.hasObject(sysuiResSelector(UI_SETTINGS_BUTTON_ID, displayId))

        private val isShowingFooter: Boolean
            get() = isShowingFooter(DEFAULT_DISPLAY)

        @JvmStatic
        @JvmOverloads
        fun waitForShadeToClose(displayId: Int = DEFAULT_DISPLAY) {
            traceSection("waitForShadeToClose") {
                // QS header view used in all configurations of Notification shade.
                sysuiResSelector("split_shade_status_bar", displayId).assertInvisible {
                    "Notification shade on dislplay $displayId didn't close"
                }
                // Asserts on new QS resId.
                sysuiResSelector("shade_header_root", displayId).assertInvisible {
                    "Notification shade on display $displayId didn't close"
                }
                // Asserts on notifications container.
                if (Flags.sceneContainer()) {
                    sysuiResSelector(UI_NOTIFICATION_SCRIM, displayId).assertInvisible {
                        "Notification shade on display $displayId didn't close"
                    }
                }
            }
        }
    }
}

private fun StandardSubjectBuilder.waitUntilGone(selector: BySelector) {
    that(uiDevice.wait(Until.gone(selector), LONG_WAIT.toMillis())).isTrue()
}

private fun StandardSubjectBuilder.waitUntilVisible(selector: BySelector) {
    that(uiDevice.wait(Until.hasObject(selector), LONG_WAIT.toMillis())).isTrue()
}
