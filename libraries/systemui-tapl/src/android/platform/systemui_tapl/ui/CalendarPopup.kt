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

package android.platform.systemui_tapl.ui

import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.platform.uiautomatorhelpers.WaitUtils.ensureThat
import android.view.Display.DEFAULT_DISPLAY
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction

/** Wrapper representing the CalendarPopup that opens when the DateTime chip is clicked. */
class CalendarPopup internal constructor(val displayId: Int = DEFAULT_DISPLAY) {
    private val panelSelector = sysuiResSelector(CALENDAR_POPUP_RES_ID, displayId)

    init {
        assertVisible()
    }

    fun assertVisible() {
        panelSelector.assertVisible()
    }

    fun assertInvisible() {
        panelSelector.assertInvisible()
    }

    /** Clicks the Month-Year header to open the year selection list. */
    fun openYearSelector() {
        val monthYearHeader =
            waitForObj(panelSelector).findObject(By.descContains("Switch to selecting a year"))
        monthYearHeader.click()
    }

    /** Returns the text displayed on the Month-Year header button. */
    fun getMonthYearHeaderText(): String {
        val headerContainer =
            waitForObj(panelSelector)
                .findObject(By.hasChild(By.descContains("Switch to selecting a year")))
        val textView = headerContainer.findObject(By.clazz("android.widget.TextView"))
        return textView.text
    }

    /** Waits for the Month-Year header button text to match the expected value. */
    fun waitForHeaderText(expectedText: String) {
        ensureThat("Month-Year header text is \"$expectedText\"") {
            getMonthYearHeaderText() == expectedText
        }
    }

    /** Clicks the Next Month button. */
    fun navigateToNextMonth() {
        val nextMonthBtn = waitForObj(panelSelector).findObject(By.descContains("next month"))
        nextMonthBtn.click()
    }

    /** Clicks the Previous Month button. */
    fun navigateToPreviousMonth() {
        val prevMonthBtn = waitForObj(panelSelector).findObject(By.descContains("previous month"))
        prevMonthBtn.click()
    }

    /** Selects a year from the year selector list. */
    fun selectYear(year: String) {
        val yearSelector = By.textContains(year).hasAncestor(By.scrollable(true))
        val yearObj = waitForObj(yearSelector)
        yearObj.click()
    }

    /** Asserts that a specific year is visible in the selector list. */
    fun assertYearVisible(year: String) {
        By.textContains(year).hasAncestor(By.scrollable(true)).assertVisible()
    }

    /** Asserts that a specific year is invisible in the selector list. */
    fun assertYearInvisible(year: String) {
        By.textContains(year).hasAncestor(By.scrollable(true)).assertInvisible()
    }

    /** Scrolls the year picker list container using a physical mouse scroll-wheel input. */
    fun scroll(direction: Direction) {
        val scrollableContainer = waitForObj(panelSelector).waitForObj(By.scrollable(true))
        val bounds = scrollableContainer.visibleBounds
        val centerX = bounds.centerX()
        val centerY = bounds.centerY()

        // Negative value scrolls down (backward), positive value scrolls up (forward)
        val scrollValue = if (direction == Direction.DOWN) -10.0 else 10.0

        val command =
            "input mouse -d $displayId scroll $centerX $centerY --axis VSCROLL,$scrollValue"
        uiDevice.executeShellCommand(command)
        uiDevice.waitForIdle()
    }

    fun dismiss() {
        Root.get(displayId).pressBackOnDisplay()
        assertInvisible()
    }

    companion object {
        private const val CALENDAR_POPUP_RES_ID = "calendar_popup_panel"
    }
}
