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

import android.app.Notification.Metric
import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.platform.helpers.ui.UiAutomatorUtils.getUiDevice
import android.platform.systemui_tapl.controller.NotificationIdentity
import android.platform.systemui_tapl.ui.NotificationStack.Companion.getNotificationCountByIdentityText
import android.platform.systemui_tapl.ui.NotificationStack.Companion.notificationByTextSelector
import android.platform.systemui_tapl.utils.DeviceUtils.LONG_WAIT
import android.platform.systemui_tapl.utils.DeviceUtils.SHORT_WAIT
import android.platform.systemui_tapl.utils.DeviceUtils.androidResSelector
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.systemui_tapl.utils.mouseHover
import android.platform.test.scenario.tapl_common.Gestures
import android.platform.test.scenario.tapl_common.TaplUiDevice
import android.platform.uiautomatorhelpers.BetterSwipe
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisibility
import android.platform.uiautomatorhelpers.DeviceHelpers.betterSwipe
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForNullableObj
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.platform.uiautomatorhelpers.FLING_GESTURE_INTERPOLATOR
import android.platform.uiautomatorhelpers.WaitUtils.ensureThat
import android.platform.uiautomatorhelpers.WaitUtils.retryIfStale
import android.view.Display.DEFAULT_DISPLAY
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.time.Duration
import java.util.regex.Pattern
import org.junit.Assert.assertNull

/** System UI test automation object representing a notification in the notification shade. */
class Notification
internal constructor(
    private val notification: UiObject2,
    private val fromLockscreen: Boolean,
    private val isHeadsUpNotification: Boolean,
    private val groupNotificationIdentity: NotificationIdentity? = null,
    // Selector of a view visible only in the expanded state.
    private val contentIsVisibleInCollapsedState: Boolean = false,
    private val isBigText: Boolean? = null,
    private val pkg: String? = null,
    selectorWhenExpanded: BySelector? = null,
    val displayId: Int = DEFAULT_DISPLAY,
) : Sized(notification.visibleBounds) {

    private val collapseSelector = By.descContains("Collapse").displayId(displayId)
    private val dismissButtonSelector = sysuiResSelector("dismiss_button", displayId)
    private val titleSelector = androidResSelector("title", displayId)
    private val messageSelector = androidResSelector("group_message_container", displayId)
    private val gutsSelector = sysuiResSelector("notification_guts", displayId).maxDepth(1)
    private val gutsSettingsSelector = sysuiResSelector("info", displayId)
    private val gutsCloseSelector = sysuiResSelector("done", displayId)
    private val bubbleButtonSelector = By.displayId(displayId).res("android", "bubble_button")
    private val snoozeButtonSelector = androidResSelector("snooze_button", displayId)
    private val undoButtonSelector = By.displayId(displayId).text("Undo")
    private val actionButtonSelector = androidResSelector("action0", displayId)
    private val bigTextSelector = androidResSelector("big_text", displayId)
    private val replyButtonSelector = androidResSelector("action0", displayId).descContains("Reply")
    private val remoteInputTextSelector = sysuiResSelector("remote_input_text", displayId)
    private val remoteInputSendSelector = sysuiResSelector("remote_input_send", displayId)
    private val replyHistoryContainer =
        androidResSelector("notification_material_reply_container", displayId)

    private fun getReplyHistorySelector(index: Int) =
        androidResSelector("notification_material_reply_text_$index", displayId)

    private val expandableNotificationRows: List<UiObject2>
        get() {
            return uiDevice.wait(
                Until.findObjects(
                    sysuiResSelector(NotificationShade.EXPANDABLE_NOTIFICATION_ROW, displayId)
                ),
                SHORT_TRANSITION_WAIT.toMillis(),
            ) ?: emptyList()
        }

    private val metricViews
        get() =
            listOf(
                MetricViewId(
                    label = androidResSelector("metric_label_0", displayId),
                    value = androidResSelector("metric_value_0", displayId),
                    chronometer = androidResSelector("metric_chronometer_0", displayId),
                ),
                MetricViewId(
                    label = androidResSelector("metric_label_1", displayId),
                    value = androidResSelector("metric_value_1", displayId),
                    chronometer = androidResSelector("metric_chronometer_1", displayId),
                ),
                MetricViewId(
                    label = androidResSelector("metric_label_2", displayId),
                    value = androidResSelector("metric_value_2", displayId),
                    chronometer = androidResSelector("metric_chronometer_2", displayId),
                ),
            )

    private val selectorWhenExpanded: BySelector = selectorWhenExpanded ?: collapseSelector

    /**
     * Verifies that the notification is in collapsed or expanded state.
     *
     * @param expectedExpanded whether the expected state is "expanded".
     */
    fun verifyExpanded(expectedExpanded: Boolean) {
        notification.assertVisibility(selector = selectorWhenExpanded, visible = expectedExpanded)
    }

    /**
     * Taps the chevron or swipes the specified notification to expand it from the collapsed state.
     *
     * @param dragging By swiping when `true`, by tapping the chevron otherwise.
     */
    fun expand(dragging: Boolean) {
        if (groupNotificationIdentity != null) {
            expandGroup(dragging)
        } else {
            verifyExpanded(false)
            toggleNonGroup(dragging, wasExpanded = false)
            verifyExpanded(true)
        }
    }

    /**
     * Taps the chevron or swipes the specified notification to collapse it from the expanded state.
     *
     * @param dragging By swiping when `true`, by tapping the chevron otherwise.
     */
    fun collapse(dragging: Boolean) {
        assertNull("Collapsing groups is not supported", groupNotificationIdentity)
        verifyExpanded(true)
        toggleNonGroup(dragging, wasExpanded = true)
        verifyExpanded(false)
    }

    /** Dismisses the notification via swipe. */
    fun dismiss() {
        val rowCountBeforeSwipe = expandableNotificationRows.size
        swipeRightOnNotification()

        // Since one group notification was swiped away, the new size shall be smaller
        ensureThat("Number of notifications decreases after swipe") {
            expandableNotificationRows.size < rowCountBeforeSwipe
        }
        // group notification shall not been found again
        groupNotificationIdentity?.let {
            notificationByTextSelector(it.summary!!).assertInvisible()
        }
    }

    /**
     * Dismisses the notification by hovering over to reveal the dismiss button, then clicking it.
     *
     * **Note:** This requires [FLAG_NOTIFICATION_ADD_X_ON_HOVER_TO_DISMISS] to be enabled.
     */
    fun dismissByClickButton() {
        notification.apply {
            // Show the dismiss button by mouse hover.
            mouseHover()

            val dismissButton =
                wait(Until.findObject(dismissButtonSelector), SHORT_TRANSITION_WAIT.toMillis())
                    ?: throw AssertionError(
                        "Dismiss button was not found in the notification after waiting."
                    )

            dismissButton.click()
        }
    }

    fun waitUntilGone() {
        notification.assertVisibility(titleSelector, false)
    }

    /**
     * Verifies that the notification is in HUN state.
     *
     * HUNs are the only notification state where:
     * 1) It's collapsed by default so it has an expand button (chevron) at the "expand status"; AND
     * 2) It shows action buttons even in the collapsed state. Because of this, we only allow
     *    assertion of HUN state for notifications that have action buttons.
     *
     * Fails if the notification is not at the HUN state defined above.
     */
    fun verifyIsHunState() {
        notification.assertVisibility(
            selector = androidResSelector(EXPAND_BUTTON_ID, displayId).desc("Expand"),
            visible = true,
            errorProvider = {
                "HUN state assertion error: The notification is found, but not " +
                    "in the HUN status, because didn't find the expand_button at the Expand status."
            },
        )
        notification.assertVisibility(
            selector = actionButtonSelector,
            visible = true,
            errorProvider = {
                "HUN state assertion error: The notification is found, but not " +
                    "in the HUN status, because didn't find an action button."
            },
        )
    }

    /**
     * Verifies that the notification is a promoted ongoing notification.
     *
     * Promoted notifications are the only notification state where the notification is always
     * expanded, so there shouldn't be an expand OR collapse caret.
     *
     * Fails if the notification is not in the promoted state defined above.
     */
    fun verifyIsPromotedOngoingState() {
        notification.assertVisibility(
            selector = androidResSelector(EXPAND_BUTTON_ID, displayId),
            visible = false,
            errorProvider = {
                "Promoted ongoing state assertion error: The notification is found, " +
                    "but is not promoted because it has an expand button."
            },
        )
    }

    fun verifyAreMetricsDisplayed(context: Context, metrics: List<Metric>) {
        require(metrics.size in 1..3)

        for (i in metricViews.indices) {
            if (i >= metrics.size) break

            val metricView = metricViews[i]
            val metric = metrics[i]
            waitForObj(
                By.copy(metricView.label).text("${metric.label}"),
                errorProvider = { "Couldn't find Metric text label = ${metric.label}" },
            )
            val shouldChronometerBeVisible = metric.value is Metric.TimeDifference

            notification.assertVisibility(
                selector = metricView.chronometer,
                visible = shouldChronometerBeVisible,
                errorProvider = {
                    "Metric chronometer visibility should be $shouldChronometerBeVisible"
                },
            )

            notification.assertVisibility(
                selector = metricView.value,
                visible = !shouldChronometerBeVisible,
                errorProvider = {
                    "Metric value visibility should be ${!shouldChronometerBeVisible}"
                },
            )
            if (!shouldChronometerBeVisible) {
                // Find a TextView having any of the textVariants (because we don't know which
                // one will be chosen -- it depends on the available space).
                val metricValueVariantsRegex =
                    metric.value.toValueString(context).textVariants.joinToString("|") {
                        Pattern.quote(it)
                    }
                waitForObj(
                    By.copy(metricView.value).text(Pattern.compile(metricValueVariantsRegex)),
                    errorProvider = { "Couldn't find Metric text label = ${metric.label}" },
                )
            }
        }
    }

    /** Swipes on the notification but not able to dismiss the notification. */
    fun swipeButNotDismiss() {
        val rowCountBeforeSwipe = expandableNotificationRows.size
        swipeRightOnNotification()

        // Since one group notification was swiped away, the new size shall be smaller
        ensureThat("Number of notifications keeping the same after swipe") {
            expandableNotificationRows.size == rowCountBeforeSwipe
        }
    }

    /**
     * Swipes vertically on the specified notification. When the notification is a HUN (heads up
     * notification), this expands the shade.
     */
    fun expandShadeFromHun(): NotificationShade {
        assertWithMessage("Not a heads-up notification").that(isHeadsUpNotification).isTrue()
        // drag straight downward by 1/4 of the screen size
        val center = notification.visibleCenter
        betterSwipe(
            startX = center.x,
            startY = center.y,
            endX = center.x,
            endY = center.y + uiDevice.getDisplayHeight(displayId) / 2,
            interpolator = FLING_GESTURE_INTERPOLATOR,
            displayId = displayId,
        )

        val shade = NotificationShade(displayId)
        // swipe to show full list. Throws if we aren't in the shade
        shade.scrollToBottom()
        shade.verifyIsShowingFooter()
        return shade
    }

    /** Returns this notification object's visible bounds. */
    fun getBounds(): Rect {
        return notification.visibleBounds
    }

    private fun toggleNonGroup(dragging: Boolean, wasExpanded: Boolean) {
        check(isBigText != null) { "It is needed to know isBigText to use toggle notification" }
        expandNotification(dragging)

        InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()

        // Expansion indicator be visible on the expanded state, and hidden on the collapsed one.
        if (wasExpanded) {
            notification.assertVisibility(selectorWhenExpanded, visible = false) {
                "Failed to verify that the notification was collapsed. " +
                    "Expected selector '$selectorWhenExpanded' to be gone after collapsing."
            }

            notification.assertVisibility(By.text(APP_NAME), false)
            notification.assertVisibility(
                By.text(NOTIFICATION_CONTENT_TEXT),
                visible = contentIsVisibleInCollapsedState,
            )
            notification.assertVisibility(By.text(NOTIFICATION_BIG_TEXT), false)
        } else {
            notification.assertVisibility(selectorWhenExpanded, visible = true) {
                "Failed to verify that the notification was expanded. " +
                    "Expected selector '$selectorWhenExpanded' to be present after expanding."
            }

            // Expanded state must contain app name.
            notification.assertVisibility(By.text(APP_NAME), true)
            if (isBigText) {
                notification.assertVisibility(By.text(NOTIFICATION_BIG_TEXT), true)
            } else {
                notification.assertVisibility(By.text(NOTIFICATION_CONTENT_TEXT), true)
            }
        }
        notification.assertVisibility(titleSelector, true)
        notification.assertVisibility(androidResSelector(APP_ICON_ID, displayId), true)
        notification.assertVisibility(androidResSelector(EXPAND_BUTTON_ID, displayId), true)
    }

    private fun expandNotification(dragging: Boolean) {
        val height: Int = notification.visibleBounds.height()
        if (dragging) {
            val center = notification.visibleCenter
            betterSwipe(
                startX = center.x,
                startY = center.y,
                endX = center.x,
                endY = center.y + 280,
                interpolator = FLING_GESTURE_INTERPOLATOR,
                displayId = displayId,
            )
        } else {
            tapExpandButton()
        }

        // There isn't an explicit contract for notification expansion, so let's assert
        // that the content height changed, which is likely.
        ensureThat("Notification height changed") { notification.visibleBounds.height() != height }
    }

    fun tapExpandButton() {
        val chevron = notification.waitForObj(androidResSelector(EXPAND_BUTTON_ID, displayId))
        Gestures.click(chevron, "Chevron")
    }

    private fun expandGroup(dragging: Boolean) {
        check(dragging) { "Only expanding by dragging is supported for group notifications" }
        val collapsedNotificationsCount =
            getNotificationCountByIdentityText(groupNotificationIdentity!!)

        // drag group notification to bottom to expand group
        val center = notification.visibleCenter
        betterSwipe(
            startX = center.x,
            startY = center.y,
            endX = uiDevice.getDisplayWidth(displayId) / 2,
            endY = uiDevice.getDisplayHeight(displayId),
            interpolator = FLING_GESTURE_INTERPOLATOR,
            displayId = displayId,
        )

        // swipe to show full list
        NotificationShade(displayId).scrollToBottom()

        // make sure the group notification expanded
        ensureThat("Notification count increases") {
            val expandNotificationsCount =
                getNotificationCountByIdentityText(groupNotificationIdentity)
            collapsedNotificationsCount < expandNotificationsCount
        }
    }

    /** Returns number of messages in the notification. */
    val messageCount: Int
        get() = notification.waitForObj(messageSelector).children.size

    /** Long press on notification to show its hidden menu (a.k.a. guts) */
    fun showGuts(): NotificationGuts {
        Gestures.longClickDownUp(
            notification,
            "Notification",
            whileHoldingFn = {
                val guts = notification.waitForObj(gutsSelector)
                guts.assertVisibility(By.text(APP_NAME), true)
                guts.assertVisibility(By.text(NOTIFICATION_CHANNEL_NAME), true)

                // Confirmation/Settings buttons
                guts.assertVisibility(gutsSettingsSelector, true)
                guts.assertVisibility(gutsCloseSelector, true)
            },
        )
        return NotificationGuts(notification)
    }

    /** Clicks the notification and verifies that the expected app opens. */
    fun clickToApp() {
        Gestures.click(notification, "Notification")
        verifyStartedApp()
    }

    /** Clicks the notification to open the bouncer. */
    @JvmOverloads
    fun clickToBouncer(fromExpandedShadeOnLockscreen: Boolean = false): Bouncer {
        assertWithMessage("The notification should be a lockscreen one")
            .that(fromLockscreen || fromExpandedShadeOnLockscreen)
            .isTrue()
        Gestures.click(notification, "Notification")
        return Bouncer(/* notification= */ this)
    }

    fun verifyStartedApp() {
        check(
            uiDevice.wait(
                Until.hasObject(By.displayId(displayId).pkg(pkg!!)),
                LAUNCH_APP_TIMEOUT.toMillis(),
            )
        ) {
            "Did not find application, $pkg, in foreground"
        }
    }

    /** Clicks "show bubble" button to show a bubble. */
    fun showBubble() {
        // Create bubble from the notification
        TaplUiDevice.waitForObject(bubbleButtonSelector, "Show bubble button").click()

        // Verify that a bubble is visible
        Root.get().bubble
    }

    /** Clicks the "show bubble" button to show a bubble bar bubble. */
    fun showBubbleBarBubble() {
        // Create bubble from the notification
        TaplUiDevice.waitForObject(bubbleButtonSelector, "Show bubble button").click()

        // Verify that a bubble is visible
        Root.get().bubbleBar
    }

    /** suppress the heads-up notification by swipe up. */
    fun suppressHunsForPackageWithSwipeUp(): Notification = also {
        val center = notification.visibleCenter
        betterSwipe(
            startX = center.x,
            startY = center.y,
            endX = uiDevice.getDisplayWidth(displayId) / 2,
            endY = 0,
            interpolator = FLING_GESTURE_INTERPOLATOR,
            displayId = displayId,
        )
    }

    /** Taps the snooze button on the notification */
    fun snooze(): Notification = also {
        ensureThat { notification.isLongClickable }

        val snoozeButton = notification.waitForObj(snoozeButtonSelector)

        Gestures.click(snoozeButton, "Snooze button")

        notification.assertVisibility(undoButtonSelector, true)

        ensureThat { !notification.isLongClickable }
    }

    /** Taps undo button on the snoozed notification */
    fun unsnooze(): Notification = also {
        ensureThat { !notification.isLongClickable }

        val undoButton = notification.waitForObj(undoButtonSelector)

        Gestures.click(undoButton, "Undo Snooze button")

        notification.assertVisibility(snoozeButtonSelector, true)

        ensureThat { notification.isLongClickable }
    }

    /** Verifies that the given notification action is enabled/disabled */
    fun verifyActionIsEnabled(actionSelectorText: String, expectedEnabledState: Boolean) {
        val actionButton =
            notification.wait(
                Until.findObject(By.text(actionSelectorText)),
                UI_RESPONSE_TIMEOUT.toMillis(),
            )

        assertThat(actionButton).isNotNull()

        ensureThat { actionButton.isEnabled == expectedEnabledState }
    }

    fun verifyTitleEquals(expected: String) {
        waitForObj(
            By.copy(titleSelector).text(expected),
            errorProvider = { "Couldn't find title with text \"$expected\"" },
        )
    }

    fun verifyBigTextEquals(expected: String) {
        waitForObj(
            By.copy(bigTextSelector).text(expected),
            errorProvider = { "Couldn't find big text with text \"$expected\"" },
        )
    }

    fun clickButton(label: String) {
        notification.waitForObj(By.text(label)).click()
    }

    fun clickSendButton() {
        notification.waitForObj(remoteInputSendSelector, SHORT_WAIT).click()
    }

    /**
     * Press the reply button, enter [text] to reply with and send.
     *
     * NOTE: Prefer using shorter strings here, as longer ones tend to have a significant effect on
     * performance on slower test devices.
     */
    fun replyWithText(text: String) {
        // Skip finding reply button if the reply area is showing. This is typically for unlock
        // reply cases.
        // TODO(b/427434352): Clean up the workaround code in this method.
        var sendSelector = notification.waitForNullableObj(remoteInputSendSelector, SHORT_WAIT)
        if (sendSelector == null) {
            // This sometimes has issues where it can't find the reply button due to a
            // StaleObjectException (b/303171388), although the button is there. So we attempt each
            // interaction three times, separately.
            retryIfStale(description = "find reply button", times = 3) {
                notification.waitForObj(replyButtonSelector, SHORT_WAIT).click()
            }
        }

        var remoteInputSelector: UiObject2? = null
        retryIfStale(description = "add reply text \"$text\"", times = 3) {
            remoteInputSelector = notification.waitForObj(remoteInputTextSelector, LONG_WAIT)
        }
        if (remoteInputSelector == null) {
            // If the screen is too small, it might be hidden by IME.
            // Dismiss the IME and try again.
            getUiDevice().pressBack()
            retryIfStale(description = "add reply text \"$text\"", times = 3) {
                remoteInputSelector = notification.waitForObj(remoteInputTextSelector, LONG_WAIT)
            }
        }
        remoteInputSelector?.text = text

        retryIfStale(description = "find send selector input", times = 3) {
            sendSelector = notification.waitForObj(remoteInputSendSelector, SHORT_WAIT)
        }
        if (sendSelector == null) {
            // If the screen is too small, it might be hidden by IME.
            // Dismiss the IME and try again.
            getUiDevice().pressBack()
            retryIfStale(description = "find send selector input", times = 3) {
                sendSelector = notification.waitForObj(remoteInputSendSelector, SHORT_WAIT)
            }
        }
        sendSelector?.click()
    }

    fun assertReplyHistoryContains(reply: String) {
        ensureThat("Reply history should contain \"$reply\"") { replyHistoryContains(reply) }
    }

    fun getUiObject(): UiObject2 = notification

    private fun replyHistoryContains(reply: String): Boolean {
        // Fail if we cannot find the container
        val container = notification.waitForObj(replyHistoryContainer, LONG_WAIT)
        return (1..3).any { i ->
            val replyObject =
                container.waitForNullableObj(getReplyHistorySelector(i), SHORT_WAIT)
                    ?: return false // We don't expect more replies
            replyObject.text == reply
        }
    }

    private fun swipeRightOnNotification() {
        val bounds = notification.visibleBounds
        val centerY = (bounds.top + bounds.bottom) / 2f
        val leftBoundary = bounds.left.toFloat()
        val rightBoundary = bounds.right.toFloat()
        // swipe from slightly to the right to avoid flakiness
        BetterSwipe.swipe(PointF(leftBoundary + 10, centerY), PointF(rightBoundary, centerY))
    }

    companion object {
        private const val APP_NAME = "Scenario"
        private val UI_RESPONSE_TIMEOUT = Duration.ofSeconds(3)
        private val LAUNCH_APP_TIMEOUT = Duration.ofSeconds(10)
        private val SHORT_TRANSITION_WAIT = Duration.ofMillis(1500)
        private val TIMEOUT_MS = LONG_WAIT.toMillis()

        private const val NOTIFICATION_CHANNEL_NAME = "Test Channel DEFAULT_IMPORTANCE"
        const val MAX_FIND_BOTTOM_ATTEMPTS = 15

        const val NOTIFICATION_TITLE_TEXT = "TEST NOTIFICATION"

        @JvmField
        val NOTIFICATION_BIG_TEXT =
            """
            lorem ipsum dolor sit amet
            lorem ipsum dolor sit amet
            lorem ipsum dolor sit amet
            lorem ipsum dolor sit amet
            """
                .trimIndent()
        private const val EXPAND_BUTTON_ID = "expand_button"
        private const val APP_ICON_ID = "icon"
        private const val NOTIFICATION_CONTENT_TEXT = "Test notification content"

        data class MetricViewId(
            val label: BySelector,
            val value: BySelector,
            val chronometer: BySelector,
        )
    }
}
