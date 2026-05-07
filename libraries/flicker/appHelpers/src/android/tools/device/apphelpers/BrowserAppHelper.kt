/*
 * Copyright (C) 2023 The Android Open Source Project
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

package android.tools.device.apphelpers

import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Point
import android.net.Uri
import android.tools.traces.component.ComponentNameMatcher
import android.tools.traces.component.IComponentNameMatcher
import android.tools.traces.parsers.WindowManagerStateHelper
import android.tools.traces.wm.WindowingMode
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.time.Duration

/**
 * Helper to launch the default browser app (compatible with AOSP)
 *
 * This helper has no other functionality but the app launch.
 *
 * This helper is used to launch an app after some operations (e.g., navigation mode change), so
 * that the device is stable before executing flicker tests
 */
class BrowserAppHelper
@JvmOverloads
constructor(
    instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation(),
    pkgManager: PackageManager = instrumentation.context.packageManager,
    appName: String = getBrowserName(pkgManager),
    appComponent: IComponentNameMatcher = getBrowserComponent(pkgManager),
) : StandardAppHelper(instrumentation, appName, appComponent) {
    override val openAppIntent =
        pkgManager.getLaunchIntentForPackage(packageName)
            ?: error("Unable to find intent for browser")

    private val device = UiDevice.getInstance(instrumentation)

    fun openThreeDotsMenu() {
        device
            .wait(Until.findObject(By.res(packageName, "menu_button")), WAIT_TIME_IN_MILLISECONDS)
            .click()
    }

    fun clickNewTabInTaskbarContextMenu() {
        device
            .wait(
                Until.findObject(
                    By.text("New tab")
                        .hasAncestor(
                            By.res(
                                "com.google.android.apps.nexuslauncher",
                                "deep_shortcut_material",
                            )
                        )
                ),
                WAIT_TIME_IN_MILLISECONDS,
            )
            .click()
    }

    fun clickNewTabInMenu() {
        device
            .wait(
                Until.findObject(By.res(packageName, "new_tab_menu_id")),
                WAIT_TIME_IN_MILLISECONDS,
            )
            .click()
    }

    /** Clicks add to home screen button in menu and clicks add when the dialog appear. */
    fun clickAddToHomeScreenInMenu() {
        // Wait for the menu to fully open by checking for a menu item that always exists
        // (e.g. New window). We should not wait on the scrollable itself as the whole menu might
        // fit without scrolling in a large screen scenario.
        findObject(By.res(packageName, NEW_WINDOW_ID))

        val scrollable =
            androidx.test.uiautomator.UiScrollable(
                androidx.test.uiautomator.UiSelector().scrollable(true)
            )
        if (scrollable.exists()) {
            scrollable.scrollTextIntoView(ADD_TO_HOME_SCREEN_TEXT)
        }
        findObject(By.text(ADD_TO_HOME_SCREEN_TEXT)).also { it.click() }
        findObject(By.res(packageName, "positive_button")).also { it.click() }
        device.waitForIdle()
    }

    /** Clicks the manage windows in the menu. */
    fun clickManageWindowsInMenu() {
        findObject(By.res(packageName, MANAGE_WINDOWS_ID)).also { it.click() }
    }

    /** Clicks new window in the menu to open a new instance of the app in a new window. */
    fun clickNewWindowInMenu() {
        findObject(By.res(packageName, NEW_WINDOW_ID)).also { it.click() }
    }

    /** Clears the Chrome application's storage and data. */
    fun clearStorage() {
        device.executeShellCommand("pm clear $packageName")
    }

    /**
     * Simulates the UI action of "tearing" a tab out of its current window.
     *
     * This gesture is intended to trigger the tab detachment behavior in applications that support
     * it. Note: The effectiveness of this function depends on the hardcoded start/end points
     * aligning with the actual UI elements (tab location, drop target area) in the application
     * under test.
     *
     * @param device The UiDevice instance used to perform the drag interaction on the device.
     * @param wmHelper A helper class instance used to retrieve window and display dimension
     *   information.
     * @param direction A direction where the tab should be dragged to.
     */
    fun performTabTearing(
        wmHelper: WindowManagerStateHelper,
        direction: TabDraggingDirection = TabDraggingDirection.TOP_LEFT,
    ) {
        require(isFreeform(wmHelper)) { "Windowing mode should be WINDOWING_MODE_FREEFORM" }
        val windowBounds = wmHelper.getWindowRegion(this).bounds
        val windowWidthInPx = windowBounds.width()
        val windowWidthInDp =
            Math.round(
                windowWidthInPx.toFloat() / context.getResources().getDisplayMetrics().density
            )
        require(windowWidthInDp >= MIN_WINDOW_WIDTH_FOR_TAB_TEARING_DP) {
            "Window width is to small to drag one of its tabs"
        }
        // Define the drag start point. Since the tab is rendered directly on a surface, we cannot
        // easily query its exact bounds. Instead, we use hardcoded offsets (300px right, 40px down)
        // from the window's top-left corner, hoping to reliably land the starting point somewhere
        // on the draggable tab area.
        val startDraggingPoint =
            Point(/* x= */ windowBounds.left + 300, /* y= */ windowBounds.top + 40)
        val endDraggingPoint =
            Point(windowBounds.left + direction.xDiff, windowBounds.top + direction.yDiff)
        device.drag(
            startDraggingPoint.x,
            startDraggingPoint.y,
            endDraggingPoint.x,
            endDraggingPoint.y,
            /* steps= */ 100,
        )
    }

    fun isFreeform(wmHelper: WindowManagerStateHelper): Boolean =
        wmHelper.getWindow(this)?.windowingMode == WindowingMode.WINDOWING_MODE_FREEFORM.value

    /**
     * Closes any known pop-up dialogs that might appear during the test.
     *
     * This function checks for and dismisses two types of pop-ups:
     * 1. **Notification Permission Pop-up:** If a pop-up asking for notification permissions is
     *    present, it clicks the "No thanks" negative button to dismiss it.
     * 2. **Ad Privacy Pop-up:** If a pop-up related to ad privacy is present, it dismisses it and
     *    then handles a follow-up "other" ad privacy popup by clicking "More" button (if present),
     *    and then pressing "Got it" button.
     *
     * The function uses `UiDevice` to interact with the device's UI and searches for specific text
     * elements to identify the pop-ups. It also includes logging to provide information about which
     * pop-ups were detected and dismissed.
     *
     * @param device The UiDevice instance used to interact with the device's UI.
     * @return `true` if any pop-up was found and dismissed, `false` otherwise.
     */
    fun closePopupsIfNeeded(device: UiDevice): Boolean {
        if (device.hasObject(By.text(NOTIFICATION_PERMISSION_TEXT))) {
            val negativeButton = device.findObject(By.res(packageName, NEGATIVE_BUTTON_ID))
            negativeButton?.click()
            Log.d(TAG, "Dismiss grant notification pop-up")
            return true
        }

        if (device.hasObject(By.text(AD_PRIVACY_TITLE_TEXT))) {
            val negativeButton = device.findObject(By.res(packageName, NEGATIVE_BUTTON_ID))
            negativeButton?.click()
            Log.d(TAG, "Dismiss ad privacy pop-up")

            // Next popup about ad privacy is showed immediately - we need to close it as well
            device.wait(
                Until.findObject(By.text(OTHER_AD_PRIVACY_TITLE_TEXT)),
                WAIT_TIME_IN_MILLISECONDS,
            )
            if (device.hasObject(By.res(packageName, MORE_BUTTON_ID))) {
                val moreButton = device.findObject(By.res(packageName, MORE_BUTTON_ID))
                moreButton?.click()
                device.waitForIdle()
                Log.d(TAG, "Click the more button")
            }

            val ackButton =
                device.wait(
                    Until.findObject(By.text(ACKNOWLEDGED_BUTTON_TEXT)),
                    WAIT_TIME_IN_MILLISECONDS,
                )
            ackButton?.click()
            Log.d(TAG, "Dismiss other ad privacy pop-up")
            device.waitForIdle()
            return true
        }

        return false
    }

    /**
     * Clicks share button.
     *
     * This will trigger the app dialog when the share button is clicked.
     */
    fun clickShareButton() {
        openThreeDotsMenu()
        device.wait(Until.findObject(By.textContains("Share")), WAIT_TIME_IN_MILLISECONDS)?.click()
        device.waitForIdle()
    }

    /**
     * Clicks voice search button in search box.
     *
     * This will trigger the permissions dialog if microphone permissions are not yet granted.
     */
    fun clickVoiceButtonInSearchBox() {
        // Navigate to NTP where the voice search button is consistently present
        openThreeDotsMenu()
        clickNewTabInMenu()

        val selector = By.res(packageName, VOICE_SEARCH_BUTTON_ID)
        val backupSelector = By.res(packageName, MIC_BUTTON_ID)

        val button =
            uiDevice.wait(Until.findObject(selector), WAIT_TIME_IN_MILLISECONDS)
                ?: uiDevice.wait(Until.findObject(backupSelector), WAIT_TIME_IN_MILLISECONDS)
                ?: error("Can't find voice search button ($selector or $backupSelector)")

        button.click()
        device.waitForIdle()
    }

    private fun findObject(selector: BySelector): UiObject2 =
        uiDevice.wait(Until.findObject(selector), WAIT_TIME_IN_MILLISECONDS)
            ?: error("Can't find object $selector")

    companion object {
        enum class TabDraggingDirection(val xDiff: Int, val yDiff: Int) {
            TOP_LEFT(xDiff = -100, yDiff = -100)
        }

        private const val TAG = "BrowserAppHelper"

        const val SHARE_BUTTON_DESC = "Share"
        const val EBAY_INTENT = "m.ebay.com"
        const val GOOGLE_INTENT = "google.com"
        private const val NOTIFICATION_PERMISSION_TEXT = "Chrome notifications make things easier"
        private const val AD_PRIVACY_TITLE_TEXT = "Turn on an ad privacy feature"
        private const val OTHER_AD_PRIVACY_TITLE_TEXT = "Other ad privacy features now available"
        private const val NEGATIVE_BUTTON_ID = "negative_button"
        private const val MORE_BUTTON_ID = "more_button"
        private const val ACKNOWLEDGED_BUTTON_TEXT = "Got it"
        private const val ADD_TO_HOME_SCREEN_TEXT = "Add to Home screen"
        private const val VOICE_SEARCH_BUTTON_ID = "voice_search_button"
        private const val MIC_BUTTON_ID = "mic_button"
        private const val MANAGE_WINDOWS_ID = "manage_all_windows_menu_id"
        private const val NEW_WINDOW_ID = "new_window_menu_id"

        private val WAIT_TIME_IN_MILLISECONDS = Duration.ofSeconds(10).toMillis()
        private const val MIN_WINDOW_WIDTH_FOR_TAB_TEARING_DP = 475

        /** Opens a specified web page in the Chrome browser. */
        fun getSpecialBrowserIntent(intentString: String): Intent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://$intentString"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        private fun getBrowserIntent(): Intent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        private fun getBrowserName(pkgManager: PackageManager): String {
            val intent = getBrowserIntent()
            val resolveInfo =
                pkgManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?: error("Unable to resolve browser activity")

            return resolveInfo.loadLabel(pkgManager).toString()
        }

        private fun getBrowserComponent(pkgManager: PackageManager): IComponentNameMatcher {
            val intent = getBrowserIntent()
            val resolveInfo =
                pkgManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?: error("Unable to resolve browser activity")
            return ComponentNameMatcher(resolveInfo.activityInfo.packageName, className = "")
        }
    }
}
