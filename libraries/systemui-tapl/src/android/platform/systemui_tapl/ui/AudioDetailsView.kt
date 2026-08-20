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

import android.media.AudioManager
import android.platform.systemui_tapl.utils.DeviceUtils.LONG_WAIT
import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.systemui_tapl.volume.panel.ui.VolumePanelSlider
import android.platform.systemui_tapl.volume.panel.ui.VolumePanelSliderImpl
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.click
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.view.Display.DEFAULT_DISPLAY
import androidx.test.uiautomator.By

/** Wrapper representing the Audio Details View in the Quick Settings shade. */
class AudioDetailsView internal constructor(val displayId: Int = DEFAULT_DISPLAY) {
    private val containerSelector = sysuiResSelector(CONTAINER_RES_ID, displayId)
    private val titleSelector = By.text(AUDIO_TITLE)
    private val backButtonSelector = By.desc(BACK_BUTTON_DESCRIPTION)

    private val outputSectionSelector = By.text(OUTPUT_SECTION_TITLE)
    private val inputSectionSelector = By.text(INPUT_SECTION_TITLE)
    private val inputDisclaimerSelector = By.text(INPUT_DISCLAIMER_TEXT)
    private val effectsSectionSelector = By.text(EFFECTS_SECTION_TITLE)

    /** Asserts that the audio details view is visible and loaded. */
    fun assertVisible() {
        containerSelector.assertVisible(timeout = LONG_WAIT)
        waitForObj(titleSelector) { "Audio details header not found" }
        waitForObj(backButtonSelector) { "Back to QS panel button not found" }
    }

    /** Verifies that the Output, Input, and Effects sections are visible. */
    fun verifySections() {
        waitForObj(outputSectionSelector) { "Output section header not found" }
        waitForObj(inputSectionSelector) { "Input section header not found" }
        waitForObj(inputDisclaimerSelector) { "Input disclaimer text not found" }
        waitForObj(effectsSectionSelector) { "Effects section header not found" }
    }

    /** Returns an access point for the media volume slider in Audio Details View. */
    val slider: VolumePanelSlider
        get() = VolumePanelSliderImpl(waitForObj(containerSelector), AudioManager.STREAM_MUSIC)

    /** Finds the back button, clicks on it and asserts that the audio details view has closed. */
    fun clickBackButton() {
        backButtonSelector.click()
        titleSelector.assertInvisible(errorProvider = { "Audio details view is dismissed" })
    }

    /** Opens the Media Output dialog by clicking the Output device bar. */
    fun openOutputDialog() {
        waitForObj(By.text(MEDIA_OUTPUT_BAR_TEXT)).click()
        waitForObj(sysuiResSelector(MEDIA_OUTPUT_DIALOG_RES_ID, displayId)) {
            "Media output dialog not found"
        }
    }

    /** Opens the Media Input dialog by clicking the Input device bar. */
    fun openInputDialog() {
        waitForObj(By.text(MEDIA_INPUT_BAR_TEXT)).click()
        waitForObj(sysuiResSelector(MEDIA_OUTPUT_DIALOG_RES_ID, displayId)) {
            "Media input dialog not found"
        }
    }

    /** Dismisses the active Media Output or Input dialog by clicking the Done button. */
    fun dismissMediaDialog() {
        waitForObj(sysuiResSelector(DONE_BUTTON_RES_ID, displayId)).click()
        sysuiResSelector(MEDIA_OUTPUT_DIALOG_RES_ID, displayId)
            .assertInvisible(errorProvider = { "Media dialog was not dismissed" })
    }

    private companion object {
        const val AUDIO_TITLE = "Audio"
        const val BACK_BUTTON_DESCRIPTION = "Back to QS panel"
        const val CONTAINER_RES_ID = "quick_settings_container"
        const val DONE_BUTTON_RES_ID = "done"
        const val EFFECTS_SECTION_TITLE = "Effects"
        const val INPUT_DISCLAIMER_TEXT = "Mic volume will be automatically adjusted"
        const val INPUT_SECTION_TITLE = "Input"
        const val MEDIA_INPUT_BAR_TEXT = "Current mic is"
        const val MEDIA_OUTPUT_BAR_TEXT = "Media will play on"
        const val MEDIA_OUTPUT_DIALOG_RES_ID = "media_output_dialog"
        const val OUTPUT_SECTION_TITLE = "Output"
    }
}
