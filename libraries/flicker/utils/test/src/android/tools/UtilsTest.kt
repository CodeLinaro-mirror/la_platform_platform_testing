/*
 * Copyright (C) 2024 The Android Open Source Project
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

package android.tools

import android.graphics.Rect
import android.tools.datatypes.Size
import android.tools.flicker.extractors.Utils
import android.tools.io.DumpType
import android.tools.testutils.CleanFlickerEnvironmentRule
import android.tools.traces.NullableDeviceStateDump
import android.tools.traces.getCurrentState
import android.tools.traces.getCurrentStateDumpNullable
import android.tools.traces.surfaceflinger.Display
import android.tools.traces.surfaceflinger.LayerTraceEntry
import android.tools.traces.surfaceflinger.Transform
import com.google.common.truth.Truth
import org.junit.Assert.assertThrows
import org.junit.ClassRule
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** Contains [android.os.traces] utils tests. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UtilsTest {
    private fun getCurrState(
        vararg dumpTypes: DumpType = arrayOf(DumpType.SF, DumpType.WM)
    ): ByteArray {
        return getCurrentState(*dumpTypes)
    }

    private fun getCurrStateDump(
        vararg dumpTypes: DumpType = arrayOf(DumpType.SF, DumpType.WM)
    ): NullableDeviceStateDump {
        return getCurrentStateDumpNullable(arrayOf(*dumpTypes), clearCacheAfterParsing = false)
    }

    private fun createDisplay(
        id: Long = 1L,
        name: String = "Display 1",
        layerStackId: Int = 0,
        isVirtual: Boolean = false,
    ): Display {
        return Display.from(
            id = id,
            name = name,
            layerStackId = layerStackId,
            size = Size.from(1080, 1920),
            layerStackSpace = Rect(0, 0, 1080, 1920),
            transform = Transform.EMPTY,
            isVirtual = isVirtual,
            dpiX = 400.0,
            dpiY = 400.0,
        )
    }

    private fun createLayerTraceEntry(displays: List<Display>): LayerTraceEntry {
        return LayerTraceEntry(
            bootTimestamp = 1L,
            monotonicTimestamp = 1L,
            clockTimestamp = null,
            hwcBlob = "",
            where = "",
            displays = displays,
            vSyncId = 1,
            _rootLayers = emptyList(),
        )
    }

    @Test
    fun canFetchCurrentDeviceState() {
        val currState = this.getCurrState()
        Truth.assertThat(currState).isNotEmpty()
    }

    @Test
    fun canFetchCurrentDeviceStateOnlyWm() {
        val currStateDump = this.getCurrState(DumpType.WM)
        Truth.assertThat(currStateDump).isNotEmpty()
        val currState = this.getCurrStateDump(DumpType.WM)
        Truth.assertThat(currState.wmState).isNotNull()
        Truth.assertThat(currState.layerState).isNull()
    }

    @Test
    fun canFetchCurrentDeviceStateOnlyLayers() {
        val currStateDump = this.getCurrState(DumpType.SF)
        Truth.assertThat(currStateDump).isNotEmpty()
        val currState = this.getCurrStateDump(DumpType.SF)
        Truth.assertThat(currState.wmState).isNull()
        Truth.assertThat(currState.layerState).isNotNull()
    }

    @Test
    fun canParseCurrentDeviceState() {
        val currState = this.getCurrStateDump()
        val wmArray = currState.wmState?.asTrace()?.entries ?: emptyList()
        Truth.assertThat(wmArray).hasSize(1)
        Truth.assertThat(wmArray.first().windowStates).isNotEmpty()
        val layersArray = currState.layerState?.asTrace()?.entries ?: emptyList()
        Truth.assertThat(layersArray).hasSize(1)
        Truth.assertThat(layersArray.first().flattenedLayers).isNotEmpty()
    }

    @Test
    fun getOnDisplayFor_returnsCorrectDisplay() {
        val display1 = createDisplay()
        val entry = createLayerTraceEntry(listOf(display1))
        val result = Utils.getOnDisplayFor(entry)
        Truth.assertThat(result).isEqualTo(display1)
    }

    @Test
    fun getOnDisplayFor_ignoresVirtualDisplays() {
        val displayVirtual = createDisplay(name = "Virtual Display", isVirtual = true)
        val entry = createLayerTraceEntry(listOf(displayVirtual))
        val error =
            assertThrows(IllegalArgumentException::class.java) { Utils.getOnDisplayFor(entry) }
        Truth.assertThat(error)
            .hasMessageThat()
            .contains("Failed to get a display for provided entry")
    }

    @Test
    fun getOnDisplayFor_ignoresOffDisplays() {
        val displayOff = createDisplay(layerStackId = Display.BLANK_LAYER_STACK)
        val entry = createLayerTraceEntry(listOf(displayOff))
        val error =
            assertThrows(IllegalArgumentException::class.java) { Utils.getOnDisplayFor(entry) }
        Truth.assertThat(error).hasMessageThat().contains("No on displays found for entry")
    }

    @Test
    fun getOnDisplayFor_failsIfMultipleOnDisplays() {
        val display1 = createDisplay(id = 1L, name = "Display 1", layerStackId = 0)
        val display2 = createDisplay(id = 2L, name = "Display 2", layerStackId = 1)
        val entry = createLayerTraceEntry(listOf(display1, display2))
        val error =
            assertThrows(IllegalArgumentException::class.java) { Utils.getOnDisplayFor(entry) }
        Truth.assertThat(error).hasMessageThat().contains("More than one on display found!")
    }

    companion object {
        @ClassRule @JvmField val ENV_CLEANUP = CleanFlickerEnvironmentRule()
    }
}
