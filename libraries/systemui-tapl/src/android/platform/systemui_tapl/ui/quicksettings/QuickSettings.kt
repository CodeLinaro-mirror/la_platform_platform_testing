/*
 * Copyright (C) 2025 The Android Open Source Project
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
package android.platform.systemui_tapl.ui.quicksettings

import android.graphics.PointF
import android.platform.helpers.ShadeUtils
import android.platform.systemui_tapl.ui.AudioDetailsView
import android.platform.systemui_tapl.ui.QSHeader
import android.platform.systemui_tapl.ui.Root
import android.platform.systemui_tapl.ui.Taskbar
import android.platform.systemui_tapl.ui.UniversalMediaObject
import android.platform.systemui_tapl.ui.UserSelectionPanel
import android.platform.systemui_tapl.utils.DeviceUtils
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.systemui_tapl.utils.SETTINGS_PACKAGE
import android.platform.systemui_tapl.utils.SYSUI_PACKAGE
import android.platform.uiautomatorhelpers.BetterSwipe
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForFirstObj
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.platform.uiautomatorhelpers.scrollUntilFound
import android.view.Display.DEFAULT_DISPLAY
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.UiSelector
import java.util.regex.Pattern

/** System UI test automation object representing quick settings in the notification shade. */
class QuickSettings internal constructor(val displayId: Int = DEFAULT_DISPLAY) {
    private val clazzNamePattern = Pattern.compile("android\\.widget\\.((Switch)|(Button))")

    private val qsContainer = sysuiResSelector("quick_settings_panel", displayId)
    private val footerSelector = sysuiResSelector("qs_footer_actions", displayId)

    private val quickSettingsScrollViewSelector: BySelector
        get() = sysuiResSelector("expanded_qs_scroll_view", displayId)

    private val quickSettingFooterSelector: BySelector
        get() = sysuiResSelector("qs_footer_actions", displayId)

    init {
        qsContainer.assertVisible { "Quick settings didn't open" }
        if (!ShadeUtils.isDualShadeConfig(Root.get(displayId).displayContext)) {
            footerSelector.assertVisible()
        } else {
            waitForObj(sysuiResSelector(POWER_BTN_RES_ID, displayId))
        }
    }

    /** Presses Edit button to open edit mode. */
    fun openEditMode(): QSEditMode {
        waitForObj(sysuiResSelector(EDIT_MODE_BTN_RES_ID, displayId)).click()
        return QSEditMode(displayId)
    }

    /** Presses Power button to open the power panel. */
    fun openPowerPanel(): PowerPanel {
        waitForObj(sysuiResSelector(POWER_BTN_RES_ID, displayId)).click()
        return PowerPanel()
    }

    /** Presses Power button to open the power menu. */
    fun openLargeScreenPowerMenu(): LargeScreenPowerMenu {
        val powerButton = waitForObj(sysuiResSelector(POWER_BTN_RES_ID, displayId))
        val bounds = powerButton.visibleBounds
        powerButton.click()
        return LargeScreenPowerMenu(bounds)
    }

    /** Presses Settings button to open Settings. */
    fun openSettings() {
        waitForObj(sysuiResSelector(SETTINGS_BUTTON_RES_ID, displayId)).click()
        By.displayId(displayId).pkg(SETTINGS_PACKAGE).assertVisible()
    }

    /** Opens the Audio Details View by clicking the volume settings button. */
    fun openAudioDetailsView(): AudioDetailsView {
        waitForObj(By.desc("Volume settings").displayId(displayId)).click()
        return AudioDetailsView(displayId)
    }

    /** Opens the user selection panel by clicking User Switch button. */
    fun openUserSelection(): UserSelectionPanel {
        // Click on the multi user switch icon. http://go/hsv/5465641194618880?node=84
        waitForObj(sysuiResSelector(MULTI_USER_SWITCH_RES_ID, displayId)).click()
        return UserSelectionPanel()
    }

    fun findComposeTile(tileDesc: String): ComposeQuickSettingsTile {
        val smallTileSelector = ComposeQuickSettingsTile.smallTileSelector(tileDesc, displayId)
        val largeTileSelector = ComposeQuickSettingsTile.largeTileSelector(tileDesc, displayId)
        val (_, selector) = waitForFirstObj(smallTileSelector, largeTileSelector)
        return ComposeQuickSettingsTile.createFrom(selector, displayId)
    }

    /** Returns the brightness slider. */
    val brightnessSlider: BrightnessSlider
        get() = BrightnessSlider(displayId)

    /** Returns the Edit Mode button. */
    val editModeButton: UiObject2
        get() = waitForObj(sysuiResSelector(EDIT_MODE_BTN_RES_ID, displayId))

    /** Returns the QS header. */
    val header: QSHeader
        get() = QSHeader()

    /**
     * Returns the visible UMO, or fails if it's not visible.
     *
     * **See:** [HSV](https://hsv.googleplex.com/6702722561605632?node=85)
     */
    val universalMediaObject: UniversalMediaObject
        get() {
            val footerTop = waitForObj(quickSettingFooterSelector).visibleBounds.top
            waitForObj(quickSettingsScrollViewSelector).scrollUntilFound(
                UniversalMediaObject.mediaCarouselScroller(displayId),
                direction = Direction.DOWN,
            ) {
                val umoBottom = it.visibleBounds.bottom
                umoBottom - footerTop <= 0
            }
            return UniversalMediaObject()
        }

    /** Swipes up back to QQS or closes shade in case of split- or dual shade. */
    fun closeWithSwipe() {
        swipeUp()
        qsContainer.assertInvisible()
    }

    /** Closes the panel by clicking outside its bounds. */
    fun closeByClickingOutside() {
        val bounds = waitForObj(qsContainer).visibleBounds
        val displayWidth = uiDevice.displayWidth
        val leftSpace = bounds.left
        val rightSpace = displayWidth - bounds.right

        check(leftSpace > 0 || rightSpace > 0) {
            "Cannot close by clicking outside: no space on sides of the panel. Panel bounds: $bounds, Display width: $displayWidth"
        }

        // Click in the middle of the larger empty space on the sides of the panel.
        val clickX =
            if (leftSpace > rightSpace) {
                leftSpace / 2
            } else {
                bounds.right + (rightSpace / 2)
            }
        val clickY = bounds.centerY()
        uiDevice.click(clickX, clickY)
        qsContainer.assertInvisible()
    }

    private fun swipeUp() {
        val displayWidth = uiDevice.getDisplayWidth(displayId)
        val displayHeight = uiDevice.getDisplayHeight(displayId)

        // Avoid triggering Overview mode by swiping from just above the Taskbar. If the Taskbar is
        // not present, the bottom of the screen is used.
        BetterSwipe.swipe(
            PointF(
                (displayWidth / 2).toFloat(),
                displayHeight.toFloat() - Taskbar.getTaskbarHeight(displayId) - 1f,
            ),
            PointF((displayWidth / 2).toFloat(), 0f),
            displayId = displayId,
        )
    }

    companion object {
        // https://hsv.googleplex.com/5291196806070272?node=109
        private const val POWER_BTN_RES_ID = "pm_lite"

        // https://hsv.googleplex.com/4765631852314624?node=446
        private const val EDIT_MODE_BTN_RES_ID = "qs_edit_mode_button"

        // https://hsv.googleplex.com/5291196806070272?node=108
        private const val SETTINGS_BUTTON_RES_ID = "settings_button_container"

        // http://go/hsv/5465641194618880?node=84
        private const val MULTI_USER_SWITCH_RES_ID = "multi_user_switch"
        private const val PAGER_CLASS_NAME = "androidx.viewpager.widget.ViewPager"
        private const val PAGER_RES_ID = "$SYSUI_PACKAGE:id/qs_pager"
        private val PAGER_SELECTOR =
            UiSelector().className(PAGER_CLASS_NAME).resourceId(PAGER_RES_ID)
        private const val PAGER_UI_OBJECT_RES_ID = "qs_pager"

        fun textFeedbackSelector(tileName: String, displayId: Int = DEFAULT_DISPLAY): BySelector {
            return DeviceUtils.sysuiResSelector("text_feedback", displayId)
                .hasDescendant(By.textContains(tileName).displayId(displayId))
        }
    }
}
