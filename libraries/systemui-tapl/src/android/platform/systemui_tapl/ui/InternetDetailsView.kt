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

package android.platform.systemui_tapl.ui

import android.platform.systemui_tapl.utils.DeviceUtils.sysuiResSelector
import android.platform.uiautomatorhelpers.DeviceHelpers.assertInvisible
import android.platform.uiautomatorhelpers.DeviceHelpers.assertVisible
import android.platform.uiautomatorhelpers.DeviceHelpers.uiDevice
import android.platform.uiautomatorhelpers.DeviceHelpers.waitForObj
import android.view.Display.DEFAULT_DISPLAY
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertTrue

/** Wrapper representing the Internet Details View that opens when the QS Tile is clicked */
class InternetDetailsView internal constructor(displayId: Int = DEFAULT_DISPLAY) {
    private val viewSelector = sysuiResSelector(DETAILS_VIEW_RES_ID, displayId)
    val view: UiObject2 = waitForObj(viewSelector)

    fun assertVisible() = viewSelector.assertVisible()

    /** Verifies the header and waits for the modal transition to complete. */
    fun verifyLoaded() {
        waitForObj(By.text("Internet")) { "Internet header not found in details view." }

        assertTrue(
            "Scanning text did not disappear within $WIFI_SEARCH_TIMEOUT.",
            uiDevice.wait(
                Until.gone(By.text("Searching for networks...")),
                WIFI_SEARCH_TIMEOUT.inWholeMilliseconds,
            ),
        )

        waitForObj(By.text("Tap a network to connect")) {
            "Instructional label 'Tap a network to connect' not found in details view."
        }
    }

    /** Asserts the presence of elements specific to a connected WiFi state. */
    fun verifyConnectedLayout() {
        waitForObj(sysuiResSelector("wifi_connected_layout")) {
            "Connected Wi-Fi layout wifi_connected_layout missing."
        }

        waitForObj(By.text("Connected")) { "Status text 'Connected' not found." }
    }

    /** Asserts the presence of elements specific to a disconnected WiFi state. */
    fun verifyDisconnectedLayout() {
        waitForObj(sysuiResSelector("internet_container")) {
            "Internet container internet_container missing in disconnected state."
        }
    }

    /** Verifies that a specific network is visible in the list. */
    fun hasNetwork(networkName: String) {
        waitForObj(sysuiResSelector("wifi_title").text(networkName)) {
            "Network '$networkName' not found with ID 'wifi_title' inside the details view."
        }
    }

    fun verifyCommonActions() {
        waitForObj(By.text("Add network")) { "'Add network' option not found." }

        waitForObj(By.desc("Go to Settings")) { "'Go to Settings' icon not found." }

        waitForObj(backButtonSelector) { "'Back to QS panel' icon not found." }
    }

    /** Finds the back button, clicks on it and asserts that the details view has closed. */
    fun clickBackButton() {
        waitForObj(backButtonSelector).click()
        viewSelector.assertInvisible(errorProvider = { "Internet details view is dismissed" })
    }

    private val backButtonSelector = By.desc("Back to QS panel")

    private companion object {
        const val DETAILS_VIEW_RES_ID = "internet_connectivity_details"
        private val WIFI_SEARCH_TIMEOUT: Duration = 30.seconds
    }
}
