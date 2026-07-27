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
import android.platform.test.rule.SurfaceFlingerRule
import android.platform.uiautomatorhelpers.WaitUtils.ensureThat
import android.view.Display
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Assume.assumeTrue
import org.junit.Rule
import java.time.Duration

abstract class DisplayModeTestBase {
    @get:Rule
    val hostDrivenRule = HostDrivenTestRule()

    @get:Rule
    val peripheralDeviceRule = PeripheralDeviceTestRule()

    @get:Rule
    val displayManagerRule = DisplayManagerRule()

    @get:Rule
    val surfaceFlingerRule = SurfaceFlingerRule()

    protected val displayManager: DisplayManager by lazy {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(DisplayManager::class.java)!!
    }

    protected fun connectExternalDisplay(size: DisplaySize): Display {
        return connectExternalDisplays(size).first()
    }

    protected fun connectExternalDisplays(vararg sizes: DisplaySize): List<Display> {
        val peripherals =
            sizes.map { DisplayPeripheral(PeripheralType.PHYSICAL, it) }.toTypedArray()
        val response = peripheralDeviceRule.requestPeripherals(*peripherals)

        val connectedDevices = response.devices.filter { it.connected }
        assertThat(connectedDevices).hasSize(sizes.size)

        return connectedDevices.map {
            val connectedDevice = it as? DisplayDevice
                ?: throw AssertionError("Unexpected peripheral device: $it")
            assertThat(connectedDevice.displayId).isGreaterThan(0)
            connectedDevice.display
        }
    }

    protected fun Display.assumeSupportsModes(vararg requiredModes: Pair<Int, Int>) {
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

    protected fun assertDisplayActiveMode(displayId: Int, expectedWidth: Int, expectedHeight: Int) {
        assertDisplayActiveModeMatches(
            displayId,
            "to be ${expectedWidth}x${expectedHeight}"
        ) { width, height -> width == expectedWidth && height == expectedHeight }
    }

    protected fun assertDisplayActiveModeResolutionBetween(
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

    protected fun Display.hasSupportedMode(mode: Pair<Int, Int>): Boolean = supportedModes
        .any { it.physicalWidth == mode.first && it.physicalHeight == mode.second }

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
