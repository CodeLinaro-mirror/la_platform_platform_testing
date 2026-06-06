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

package android.platform.systemui_tapl.ui.quicksettings

import android.graphics.Point
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.doubleTapAt
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector

/**
 * System UI test automation object representing a movable component in the Edit mode Layout tab.
 */
class QSEditShadeComponent(val component: Component) {

    /** The component's [BySelector] */
    private val selector: BySelector = By.res("$COMPONENT_TAG_PREFIX${component.name}")

    init {
        selector.assertVisible()
    }

    /** Enum class representing the movable components displayed in the layout tab. */
    enum class Component {
        BRIGHTNESS,
        TILES_GRID,
        MEDIA,
    }

    /** Assert the position of the component in a column */
    fun assertPosition(position: Int): Boolean {
        with(waitForObj(selector)) {
            return this.accessibilityNodeInfo.collectionItemInfo.rowIndex == position
        }
    }

    /** Returns a safe [Point] to use for clicking on the component */
    fun getClickTarget(): Point {
        with(waitForObj(selector)) {
            return visibleCenter
        }
    }

    /** Double clicks on the component. */
    fun doubleClick() {
        val target = getClickTarget()
        uiDevice.doubleTapAt(target.x, target.y)
    }

    /** Clicks on the component. */
    fun click() {
        waitForObj(selector).apply { click(getClickTarget()) }
    }

    private companion object {
        const val COMPONENT_TAG_PREFIX = "component_"
    }
}
