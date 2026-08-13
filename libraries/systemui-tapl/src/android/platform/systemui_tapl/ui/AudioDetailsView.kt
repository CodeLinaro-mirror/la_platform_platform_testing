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

import android.platform.systemui_tapl.utils.DeviceUtils.LONG_WAIT
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.click
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.view.Display.DEFAULT_DISPLAY
import androidx.test.uiautomator.By

/** Wrapper representing the Audio Details View in the Quick Settings shade. */
class AudioDetailsView internal constructor(displayId: Int = DEFAULT_DISPLAY) {
    private val containerSelector = sysuiResSelector(CONTAINER_RES_ID, displayId)
    private val titleSelector = By.text(AUDIO_TITLE)
    private val backButtonSelector = By.desc(BACK_BUTTON_DESCRIPTION)

    /** Asserts that the audio details view is visible and loaded. */
    fun assertVisible() {
        containerSelector.assertVisible(timeout = LONG_WAIT)
        waitForObj(titleSelector) { "Audio details header not found" }
        waitForObj(backButtonSelector) { "Back to QS panel button not found" }
    }

    /** Finds the back button, clicks on it and asserts that the audio details view has closed. */
    fun clickBackButton() {
        backButtonSelector.click()
        titleSelector.assertInvisible(errorProvider = { "Audio details view is dismissed" })
    }

    private companion object {
        const val CONTAINER_RES_ID = "quick_settings_container"
        const val AUDIO_TITLE = "Audio"
        const val BACK_BUTTON_DESCRIPTION = "Back to QS panel"
    }
}
