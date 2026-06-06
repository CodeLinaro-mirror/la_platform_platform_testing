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

import android.graphics.Rect
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import androidx.test.uiautomator.By
import com.android.launcher3.tapl.LauncherInstrumentation
import java.util.regex.Pattern

/** System UI test automation object representing the panel with power controls aka "power menu". */
class LargeScreenPowerMenu internal constructor(private val powerButtonBounds: Rect) {
    init {
        POWER_MENU_SELECTOR.assertVisible()
        POWER_OFF_BUTTON_SELECTOR.assertVisible()
    }

    /** Closes the panel and returns to the previous UI object. */
    fun close() {
        LauncherInstrumentation().pressBack()
        POWER_MENU_SELECTOR.assertInvisible()
        POWER_OFF_BUTTON_SELECTOR.assertInvisible { "System power menu is visible" }
    }

    /** Closes the large screen power menu by clicking the power button again. */
    fun closeByClickingButtonAgain() {
        uiDevice.click(powerButtonBounds.centerX(), powerButtonBounds.centerY())
        POWER_MENU_SELECTOR.assertInvisible()
    }

    private companion object {
        private val POWER_MENU_SELECTOR = sysuiResSelector("large_screen_power_menu")

        // https://hsv.googleplex.com/6244730548518912?node=13
        private val POWER_OFF_BUTTON_SELECTOR =
            By.text(Pattern.compile("Power off", Pattern.CASE_INSENSITIVE))
    }
}
