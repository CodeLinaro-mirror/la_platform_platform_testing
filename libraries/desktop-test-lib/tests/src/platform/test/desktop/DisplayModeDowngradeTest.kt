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

package platform.test.desktop

import android.hardware.display.DisplayManager
import android.platform.test.rule.DisplayManagerRule
import android.platform.test.rule.DisplayTarget.EXTERNAL
import android.platform.test.rule.SurfaceFlingerRule
import android.platform.uiautomatorhelpers.WaitUtils.ensureThat
import android.view.Display
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration

@RunWith(AndroidJUnit4::class)
class DisplayModeDowngradeTest {
    @get:Rule
    val hostDrivenRule = HostDrivenTestRule()

    @get:Rule
    val peripheralDeviceRule = PeripheralDeviceTestRule()

    @get:Rule
    val displayManagerRule = DisplayManagerRule()

    @get:Rule
    val surfaceFlingerRule = SurfaceFlingerRule()

    private val displayManager: DisplayManager by lazy {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(DisplayManager::class.java)!!
    }

    @HostDrivenTest
    @Test
    fun testSetUserPreferredDisplayMode_downgradesWhenRejected() {
        // Connect external 1080p display, ensure that it supports all required modes for the test
        val externalDisplay = connectExternalDisplay(DisplaySize.SIZE_1080P)
        externalDisplay.assumeSupportsModes(640 to 480, 1280 to 720, 1920 to 1080)

        // Set user preference to 480p resolution
        displayManagerRule.setUserPreferredDisplayMode(
            externalDisplay.displayId,
            Display.Mode.Builder().setResolution(640, 480).setRefreshRate(60f).build()
        )
        assertDisplayActiveMode(externalDisplay.displayId, 640, 480)

        // Limit maximum resolution to 720p, all modes above will be rejected by SF
        surfaceFlingerRule.setDisplayModeConstraints(
            displays = EXTERNAL, maxPixelCount = 1280L * 720L
        )

        // Try to set user preference to 1080p resolution
        displayManagerRule.setUserPreferredDisplayMode(
            externalDisplay.displayId,
            Display.Mode.Builder().setResolution(1920, 1080).setRefreshRate(60f).build()
        )

        // Assert that display mode downgraded
        assertDisplayActiveModeResolutionBetween(
            externalDisplay.displayId,
            minPixelsExcluding = 640L * 480L,
            maxPixelsIncluding = 1280L * 720L
        )
    }

    private fun connectExternalDisplay(size: DisplaySize): Display {
        val response =
            peripheralDeviceRule.requestPeripherals(
                DisplayPeripheral(PeripheralType.PHYSICAL, size)
            )

        val connectedDevices = response.devices.filter { it.connected }
        assertThat(connectedDevices).hasSize(1)

        val connectedDevice = connectedDevices.first() as? DisplayDevice
            ?: throw AssertionError("Unexpected peripheral device: $connectedDevices")
        assertThat(connectedDevice.displayId).isGreaterThan(0)

        return connectedDevice.display
    }

    private fun Display.assumeSupportsModes(vararg requiredModes: Pair<Int, Int>) {
        val hasRequiredModes = requiredModes.all { requiredMode ->
            supportedModes.any {
                it.physicalWidth == requiredMode.first
                        && it.physicalHeight == requiredMode.second
            }
        }

        val requiredModesStr = requiredModes.joinToString(", ") { "${it.first}x${it.second}" }
        val actualModesStr =
            supportedModes.joinToString(", ") { "${it.physicalWidth}x${it.physicalHeight}" }

        assumeTrue(
            "Display must support the required modes ($requiredModesStr). " +
                    "Actual supported modes: $actualModesStr",
            hasRequiredModes
        )
    }

    private fun assertDisplayActiveMode(displayId: Int, expectedWidth: Int, expectedHeight: Int) {
        assertDisplayActiveModeMatches(
            displayId,
            "to be ${expectedWidth}x${expectedHeight}"
        ) { width, height -> width == expectedWidth && height == expectedHeight }
    }

    private fun assertDisplayActiveModeResolutionBetween(
        displayId: Int,
        minPixelsExcluding: Long,
        maxPixelsIncluding: Long
    ) {
        assertDisplayActiveModeMatches(
            displayId,
            "resolution to be strictly greater than $minPixelsExcluding and at most $maxPixelsIncluding pixels"
        ) { width, height ->
            val pixels = width.toLong() * height.toLong()
            pixels > minPixelsExcluding && pixels <= maxPixelsIncluding
        }
    }

    private fun assertDisplayActiveModeMatches(
        displayId: Int,
        conditionDescription: String,
        condition: (width: Int, height: Int) -> Boolean
    ) {
        val display = displayManager.getDisplay(displayId)
        val uniqueId = display?.uniqueId ?: throw AssertionError("Display $displayId not found")
        val numericId = uniqueId.split(":").last()

        // Assert DM state
        ensureThat(
            "Active mode $conditionDescription for display $displayId in DM",
            DEFAULT_ASSERTION_TIMEOUT,
            errorProvider = {
                val mode = getActiveMode(displayId)
                val actualMode = mode?.let { "${it.physicalWidth}x${it.physicalHeight}" } ?: "null"
                "Expected active mode $conditionDescription for display $displayId in DM, but was $actualMode"
            }
        ) {
            val mode = getActiveMode(displayId)
            mode != null && condition(mode.physicalWidth, mode.physicalHeight)
        }

        // Assert SF state
        ensureThat(
            "Active mode $conditionDescription for display $displayId in SF",
            DEFAULT_ASSERTION_TIMEOUT,
            errorProvider = {
                val sfModes = surfaceFlingerRule.getDisplayActiveModes()
                val sfModesStr =
                    sfModes.entries.joinToString(", ") {
                        "${it.key}: ${it.value.width}x${it.value.height}"
                    }
                "Expected active mode $conditionDescription for display $displayId (numericId: $numericId) in SF, " +
                        "but modes were: $sfModesStr"
            }
        ) {
            val sfModes = surfaceFlingerRule.getDisplayActiveModes()
            val sfMode = sfModes[numericId]
            sfMode != null && condition(sfMode.width, sfMode.height)
        }
    }

    private fun getActiveMode(displayId: Int): Display.Mode? =
        displayManager.getDisplay(displayId)?.mode

    private companion object {
        private val DEFAULT_ASSERTION_TIMEOUT = Duration.ofMillis(30_000)
    }
}
