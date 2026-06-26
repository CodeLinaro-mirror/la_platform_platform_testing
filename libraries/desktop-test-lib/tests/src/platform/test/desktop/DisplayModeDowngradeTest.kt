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

import android.platform.test.rule.DisplayTarget.EXTERNAL
import android.view.Display
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DisplayModeDowngradeTest : DisplayModeTestBase() {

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
}
