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

import android.graphics.Point
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.uiautomatorhelpers.BetterSwipe
import android.platform.uiautomatorhelpers.DeviceHelpers
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.click
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.view.Display.DEFAULT_DISPLAY
import android.view.animation.DecelerateInterpolator
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/** System UI test automation object representing QS edit mode. */
class QSEditMode(val displayId: Int = DEFAULT_DISPLAY) {
    private val editModeRootSelector = sysuiResSelector(EDIT_MODE_ROOT_TAG, displayId)
    private val currentTilesGridSelector = sysuiResSelector(CURRENT_TILES_GRID_TAG, displayId)
    private val availableTilesGridSelector = sysuiResSelector(AVAILABLE_TILES_GRID_TAG, displayId)
    private val editModeTitleSelector = By.text(EDIT_MODE_TITLE_TEXT).displayId(displayId)
    private val backArrowSelector = By.desc(BACK_ARROW_CONTENT_DESCRIPTION).displayId(displayId)
    private val removeButtonSelector = By.hasChild(By.text(REMOVE_BUTTON_TEXT)).displayId(displayId)
    private val editModeLayoutTabRootSelector =
        sysuiResSelector(EDIT_MODE_LAYOUT_TAB_ROOT_TAG, displayId)
    private val editTabSelector = By.hasChild(By.text(EDIT_TAB_TEXT)).displayId(displayId)
    private val layoutTabSelector = By.hasChild(By.text(LAYOUT_TAB_TEXT)).displayId(displayId)

    init {
        editModeTitleSelector.assertVisible()
    }

    /** Closes edit mode and returns to QS. */
    fun close() {
        backArrowSelector.click()
        currentTilesGridSelector.assertInvisible { "QS edit mode is visible" }
    }

    /**
     * Scrolls edit mode until [tile] is visible.
     *
     * This will throw an [AssertionError] if the tile isn't found.
     *
     * @param tile the [QSEditTile] to find when scrolling
     * @param scrollingUp whether or not we should scroll up to find the tile. The direction refers
     *   to the gesture, a drag UP scrolls to reveal tiles further down in the list.
     */
    fun scrollToTile(tile: QSEditTile, scrollingUp: Boolean) {
        if (DeviceHelpers.waitForNullableObj(tile.selector) == null) {
            val gridUiObject = waitForObj(editModeRootSelector)
            val selector = tile.selector
            gridUiObject.scrollUntilFound(selector, scrollingUp).let {
                assertNotNull("Could not find tile $selector", it)
            }
        }
    }

    /**
     * Long presses [source] and drags to [target]
     *
     * This will throw an error if [source] or [target] isn't found.
     */
    fun longPressAndDrag(source: QSEditTile, target: QSEditTile) {
        BetterSwipe.swipe(source.getClickTarget()) {
            // Pause before the swipe to simulate a long press
            pause()

            // Get the target's visibleCenter after the long press to ensure it's not stale.
            val endTarget = waitForObj(target.selector).visibleCenter

            // Drag to the target's center
            to(
                end = endTarget,
                duration = Duration.ofMillis(1000),
                interpolator = DecelerateInterpolator(),
            )

            // Pause at the end of the gesture before releasing to make sure the list is updated
            pause()
        }
    }

    /**
     * Long presses [source] and drags to [target]
     *
     * This will throw an error if [source] or [target] isn't found.
     */
    fun longPressAndDrag(source: QSEditShadeComponent, target: QSEditShadeComponent) {
        BetterSwipe.swipe(source.getClickTarget()) {
            // Pause before the swipe to simulate a long press
            pause()

            // Get the target's click target after the long press to ensure it's not stale.
            val endTarget = target.getClickTarget()

            // Drag to the target's center
            to(
                end = endTarget,
                duration = Duration.ofMillis(1000),
                interpolator = DecelerateInterpolator(),
            )

            // Pause at the end of the gesture before releasing to make sure the list is updated
            pause()
        }
    }

    /**
     * Clicks on the top app bar Remove button
     *
     * Throws an [AssertionError] if the button isn't clickable
     */
    fun clickOnRemoveButton() {
        with(waitForObj(removeButtonSelector)) {
            assertTrue(isClickable)
            click()
        }
    }

    /**
     * Asserts the top app bar Remove button's state.
     *
     * The Remove button is disabled if there's no selected tile or if the selection is not
     * removable
     */
    fun assertRemoveButtonState(isEnabled: Boolean) {
        val uiObject = waitForObj(removeButtonSelector)
        assertEquals(isEnabled, uiObject.isEnabled)
    }

    /**
     * Clicks on the bottom Edit tab button
     *
     * Throws an [AssertionError] if the button isn't clickable
     */
    fun selectEditTab() {
        with(waitForObj(editTabSelector)) {
            assertTrue(isClickable)
            click()
        }
        currentTilesGridSelector.assertVisible()
        assertEditTabSelected()
    }

    /**
     * Clicks on the bottom Layout tab button
     *
     * Throws an [AssertionError] if the button isn't clickable
     */
    fun selectLayoutTab() {
        with(waitForObj(layoutTabSelector)) {
            assertTrue(isClickable)
            click()
        }
        editModeLayoutTabRootSelector.assertVisible()
        assertLayoutTabSelected()
    }

    fun assertAvailableTilesDisappeared() {
        availableTilesGridSelector.assertInvisible()
    }

    /** Assert that the bottom Edit tab is selected. */
    private fun assertEditTabSelected() {
        with(waitForObj(editTabSelector)) { assertTrue(this.isSelected) }
    }

    /** Assert that the bottom Layout tab is selected. */
    private fun assertLayoutTabSelected() {
        with(waitForObj(layoutTabSelector)) { assertTrue(this.isSelected) }
    }

    private fun UiObject2.scrollUntilFound(selector: BySelector, scrollingUp: Boolean): UiObject2? {
        val offset = visibleBounds.height() * .25f * if (scrollingUp) -1 else 1
        (0 until 10).forEach { _ ->
            val f = findObject(selector)
            if (f != null) return f

            // Swipe from the center of the screen to avoid closing the shade accidentally
            BetterSwipe.swipe(
                visibleCenter,
                Point(visibleCenter.x, visibleCenter.y + offset.toInt()),
            )
        }
        return null
    }

    private companion object {
        // https://hsv.googleplex.com/4773243557773312?node=37
        private val EDIT_MODE_ROOT_TAG = "EditModeRoot"

        // https://hsv.googleplex.com/4784770226585600?node=20
        private val CURRENT_TILES_GRID_TAG = "CurrentTilesGrid"

        // https://hsv.googleplex.com/4784770226585600?node=45
        private val AVAILABLE_TILES_GRID_TAG = "AvailableTilesGrid"

        // https://hsv.googleplex.com/4784770226585600?node=97
        private val EDIT_MODE_TITLE_TEXT = "Edit tiles"

        // https://hsv.googleplex.com/4784770226585600?node=95
        private val BACK_ARROW_CONTENT_DESCRIPTION = "Navigate up"

        // https://hsv.googleplex.com/4623996246032384?node=92
        private val REMOVE_BUTTON_TEXT = "Remove"

        // https://hsv.googleplex.com/6483475325517824?node=1381
        private val EDIT_MODE_LAYOUT_TAB_ROOT_TAG = "EditModeLayoutTabRoot"

        // https://hsv.googleplex.com/6699094562045952?node=1483
        private val EDIT_TAB_TEXT = "Edit"

        // https://hsv.googleplex.com/6699094562045952?node=1489
        private val LAYOUT_TAB_TEXT = "Layout"
    }
}
