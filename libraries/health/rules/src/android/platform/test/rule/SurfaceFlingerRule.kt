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

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.regex.Pattern

enum class DisplayTarget {
    ALL,
    EXTERNAL
}

data class ActiveDisplayMode(val width: Int, val height: Int)

/**
 * JUnit rule to control SurfaceFlinger backdoors in tests.
 */
class SurfaceFlingerRule @JvmOverloads constructor(
    private val uiDevice: UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
) : TestWatcher() {
    private var constraintsModified = false

    fun setDisplayModeConstraints(
        displays: DisplayTarget = DisplayTarget.ALL,
        displayIds: List<Long> = emptyList(),
        maxPixelCount: Long? = null
    ) {
        val parts = mutableListOf<String>()

        if (displayIds.isNotEmpty()) {
            parts.add("displays=" + displayIds.joinToString("+") { "id$it" })
        } else if (displays == DisplayTarget.EXTERNAL) {
            parts.add("displays=external")
        }

        if (maxPixelCount != null) {
            parts.add("max_pixel_count=$maxPixelCount")
        }

        setDisplayModeConstraints(parts.joinToString(","))
    }

    /** Sets the SurfaceFlinger debug mode constraints and marks it for cleanup. */
    fun setDisplayModeConstraints(constraints: String) {
        uiDevice.executeShellCommand("sfdo debug-mode-constraints \"$constraints\"")
        constraintsModified = true
    }

    /** Extracts information about current displays and their active modes from dumpsys. */
    fun getDisplayActiveModes(): Map<String, ActiveDisplayMode> {
        val dumpsys = uiDevice.executeShellCommand("dumpsys SurfaceFlinger")
        val modes = mutableMapOf<String, ActiveDisplayMode>()

        val displayPattern = Pattern.compile("Display (\\d+)")
        val resolutionPattern = Pattern.compile("resolution=(\\d+)x(\\d+)")

        val lines = dumpsys.split("\n")
        var currentDisplay: String? = null

        for (line in lines) {
            val displayMatcher = displayPattern.matcher(line)
            if (displayMatcher.find()) {
                currentDisplay = displayMatcher.group(1)
            }

            if (currentDisplay != null && line.contains("activeMode")) {
                val resolutionMatcher = resolutionPattern.matcher(line)
                if (resolutionMatcher.find()) {
                    val width = resolutionMatcher.group(1)?.toInt() ?: continue
                    val height = resolutionMatcher.group(2)?.toInt() ?: continue
                    modes[currentDisplay] = ActiveDisplayMode(width, height)
                    currentDisplay = null
                }
            }
        }
        return modes
    }

    override fun finished(description: Description?) {
        if (constraintsModified) {
            uiDevice.executeShellCommand("sfdo debug-mode-constraints \"\"")
            constraintsModified = false
        }
    }
}
