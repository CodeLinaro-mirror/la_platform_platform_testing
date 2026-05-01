/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package platform.test.desktop

import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject

/**
 * Controller for VKMS (Virtual Kernel Mode Setting) operations on the device.
 * Encapsulates communication with the `vkms_controller` CLI.
 * It expects that the device already has VKMS initialized with all displays
 * with [REQUIRED_DISPLAY_SIZES].
 */
class VkmsController {

    private val vkmsScreens: List<VkmsPreset> by lazy { queryRequiredScreens() }

    fun isAvailable(): Boolean =
        try {
            val output = executeShellCommand("vkms_controller list-presets")
            output.contains("Supported Screen Presets")
        } catch (_: Exception) {
            false
        }

    fun isInitialized(): Boolean {
        if (!isAvailable()) return false
        val displays = getConnectedDisplays()
        val allScreensPresent = vkmsScreens.all { screen ->
            displays.values.any { it.name == screen.name }
        }
        if (allScreensPresent) {
            Log.i(TAG, "VKMS is already setup")
            return true
        }
        return false
    }

    fun disconnectAllPeripherals() {
        val displays = getConnectedDisplays()

        // Disconnect all connected displays (except index 0 which is the default built-in display)
        for ((index, display) in displays) {
            if (index != 0 && display.status == VkmsDisplayStatus.CONNECTED) {
                Log.i(TAG, "Disconnecting display $index (${display.name})")
                executeShellCommand("vkms_controller hotplug $index disconnected")
            }
        }
    }

    fun connectDisplay(size: DisplaySize) {
        val connectorId = mapSizeToVkmsConnectorId(size)
        executeShellCommand("vkms_controller hotplug $connectorId connected")
    }

    private fun mapSizeToVkmsConnectorId(size: DisplaySize): Int {
        val targetResolution = size.width to size.height
        val screen = vkmsScreens.find { it.resolution == targetResolution }
            ?: throw IllegalStateException("No screen found for resolution $targetResolution")

        val displays = getConnectedDisplays()
        val entry = displays.entries.find { it.value.name == screen.name }
            ?: throw IllegalStateException("No VKMS display found with name ${screen.name}")

        return entry.key
    }

    private fun executeShellCommand(command: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().getUiAutomation()
            .executeShellCommand(command)
        val fis = ParcelFileDescriptor.AutoCloseInputStream(pfd)
        return fis.bufferedReader().use { it.readText() }
    }

    private fun getPresets(): Map<String, List<VkmsPreset>> {
        val output = executeShellCommand("vkms_controller list-presets --json")
        val json = JSONObject(output)
        val keys = json.keys()
        return buildMap {
            while (keys.hasNext()) {
                val connector = keys.next()
                val presetsJson = json.getJSONArray(connector)
                put(connector, (0 until presetsJson.length()).map { i ->
                    val presetObj = presetsJson.getJSONObject(i)
                    val resolutionStr = presetObj.getString("default_resolution")
                    val parts = resolutionStr.split("x")
                    VkmsPreset(
                        name = presetObj.getString("preset_name"),
                        resolution = Pair(parts[0].toInt(), parts[1].toInt())
                    )
                })
            }
        }
    }

    private fun queryRequiredScreens(): List<VkmsPreset> {
        val presets = getPresets()

        // Choose the default display which will not be allowed to disconnect, since we always
        // must have at least one display in the system.
        // Let's use the first display with eDP connector type.
        val defaultName = getPresets()["eDP"]?.firstOrNull()?.name
            ?: throw IllegalStateException("No presets found for eDP connector type")

        return REQUIRED_DISPLAY_SIZES.map { size ->
            val targetResolution = Pair(size.width, size.height)
            presets.values.flatten()
                .filter { it.name != defaultName }
                .find { it.resolution == targetResolution }
                ?.let { preset ->
                    VkmsPreset(
                        name = preset.name,
                        resolution = preset.resolution
                    )
                }
                ?: throw IllegalStateException(
                    "No matching preset found for required size:" +
                            " ${size.width}x${size.height}"
                )
        }
    }

    private fun getConnectedDisplays(): Map<Int, VkmsDisplay> {
        val output = executeShellCommand("vkms_controller list-displays --json")
        val json = JSONObject(output)
        val displaysJson = json.getJSONObject("displays")
        val result = mutableMapOf<Int, VkmsDisplay>()
        val keys = displaysJson.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val index = key.toInt()
            val displayObj = displaysJson.getJSONObject(key)
            result[index] = VkmsDisplay(
                name = displayObj.getString("display_name"),
                status = VkmsDisplayStatus.fromString(displayObj.getString("status"))
            )
        }
        return result
    }

    private enum class VkmsDisplayStatus {
        CONNECTED,
        DISCONNECTED;

        companion object {
            fun fromString(value: String): VkmsDisplayStatus =
                when (value) {
                    "Connected" -> CONNECTED
                    "Disconnected" -> DISCONNECTED
                    else -> throw IllegalArgumentException("Unknown status: $value")
                }
        }
    }

    private data class VkmsDisplay(
        val name: String,
        val status: VkmsDisplayStatus
    )

    private data class VkmsPreset(
        val name: String,
        val resolution: Pair<Int, Int>
    )

    companion object {
        private const val TAG = "VkmsController"

        private val REQUIRED_DISPLAY_SIZES = listOf(
            DisplaySize.SIZE_1080P,
            DisplaySize.SIZE_4K
        )
    }
}
