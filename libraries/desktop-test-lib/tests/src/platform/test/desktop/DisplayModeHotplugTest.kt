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

import android.view.Display
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DisplayModeHotplugTest : DisplayModeTestBase() {

    @HostDrivenTest
    @Test
    fun testSetUserPreferredDisplayMode_persistsAcrossHotplug() {
        // Connect external 1080p display, ensure that it supports all required modes for the test
        var externalDisplay = connectExternalDisplay(DisplaySize.SIZE_1080P)
        externalDisplay.assumeSupportsModes(1280 to 720, 1920 to 1080)

        // Set user preference to 1280x720 resolution
        displayManagerRule.setUserPreferredDisplayMode(
            externalDisplay.displayId,
            Display.Mode.Builder().setResolution(1280, 720).setRefreshRate(60f).build(),
            /* storeMode= */ true
        )
        assertDisplayActiveMode(externalDisplay.displayId, 1280, 720)

        // Disconnect display
        peripheralDeviceRule.disconnectAll()

        // Connect (hotplug) again
        externalDisplay = connectExternalDisplay(DisplaySize.SIZE_1080P)

        // Assert that it is still 1280x720 resolution
        assertDisplayActiveMode(externalDisplay.displayId, 1280, 720)
    }

    @HostDrivenTest
    @Test
    fun testSetUserPreferredDisplayMode_multipleDisplaysPersistsAcrossHotplug() {
        // Connect 1080p display and 4K display
        val displays = connectExternalDisplays(DisplaySize.SIZE_1080P, DisplaySize.SIZE_4K)
        // Find displays based on their supported modes
        val (display1080p, display4K) = displays.find1080pAnd4k()

        display1080p.assumeSupportsModes(1280 to 720, 1920 to 1080)
        display4K.assumeSupportsModes(1920 to 1080, 3840 to 2160)

        // Set user preference on both displays
        displayManagerRule.setUserPreferredDisplayMode(
            display1080p.displayId,
            Display.Mode.Builder().setResolution(1280, 720).setRefreshRate(60f).build(),
            /* storeMode= */ true
        )
        displayManagerRule.setUserPreferredDisplayMode(
            display4K.displayId,
            Display.Mode.Builder().setResolution(1920, 1080).setRefreshRate(60f).build(),
            /* storeMode= */ true
        )
        assertDisplayActiveMode(display1080p.displayId, 1280, 720)
        assertDisplayActiveMode(display4K.displayId, 1920, 1080)

        // Disconnect displays
        peripheralDeviceRule.disconnectAll()

        // Connect (hotplug) again
        val reconnectedDisplays =
            connectExternalDisplays(DisplaySize.SIZE_1080P, DisplaySize.SIZE_4K)
        val (reconnectedDisplay1080p, reconnectedDisplay4K) = reconnectedDisplays.find1080pAnd4k()

        // Assert that both displays persisted their preferences and restored them correctly
        assertDisplayActiveMode(reconnectedDisplay1080p.displayId, 1280, 720)
        assertDisplayActiveMode(reconnectedDisplay4K.displayId, 1920, 1080)
    }

    private fun List<Display>.find1080pAnd4k(): Pair<Display, Display>  {
        val display4K = first { it.hasSupportedMode(3840 to 2160) }
        val display1080p = first { it != display4K }
        return display1080p to display4K
    }
}
