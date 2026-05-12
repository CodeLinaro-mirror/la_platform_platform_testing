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

package android.platform.test.rule

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * JUnit rule to control DisplayManager in tests
 */
class DisplayManagerRule @JvmOverloads constructor(
    private val context: Context =
        InstrumentationRegistry.getInstrumentation().targetContext,
    private val uiDevice: UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
) : TestWatcher() {

    private val modifiedDisplayIds = mutableSetOf<Int>()

    private val displayManager: DisplayManager by lazy {
        context.getSystemService(DisplayManager::class.java)!!
    }

    /** Sets the user preferred display mode */
    fun setUserPreferredDisplayMode(
        displayId: Int,
        mode: Display.Mode,
        storeMode: Boolean = false
    ) {
        displayManager.setUserPreferredDisplayMode(displayId, mode, storeMode)
        modifiedDisplayIds.add(displayId)
    }

    override fun finished(description: Description?) {
        for (displayId in modifiedDisplayIds) {
            uiDevice.executeShellCommand("cmd display clear-user-preferred-display-mode $displayId")
        }
        modifiedDisplayIds.clear()
    }
}
