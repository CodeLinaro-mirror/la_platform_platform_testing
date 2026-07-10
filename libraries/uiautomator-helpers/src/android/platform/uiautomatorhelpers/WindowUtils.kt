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

package android.platform.uiautomatorhelpers

import android.accessibilityservice.AccessibilityServiceInfo
import android.platform.uiautomatorhelpers.WaitUtils.ensureThat
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Duration

object WindowUtils {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** The window must have an accessibilityTitle associated with it for this to work. */
    fun waitForWindowFocus(windowTitle: String, timeout: Duration = Duration.ofSeconds(15)) {
        waitForFocus(timeout, windowTitle) { window -> window.title?.toString() == windowTitle }
    }

    /** Match any window with a root view of [packageName] */
    fun waitForAnyWindowFocus(packageName: String, timeout: Duration = Duration.ofSeconds(15)) {
        waitForFocus(timeout, packageName) { window -> window.root?.packageName == packageName }
    }

    private fun waitForFocus(
        timeout: Duration,
        name: String,
        validator: (window: AccessibilityWindowInfo) -> Boolean,
    ) {
        val uiAutomation = instrumentation.uiAutomation

        // Flag is required to be set in order to read window titles
        val info = uiAutomation.serviceInfo
        if (info != null) {
            val oldFlags = info.flags
            val newFlags = oldFlags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            if (oldFlags != newFlags) {
                info.flags = newFlags
                uiAutomation.serviceInfo = info
            }
        }
        ensureThat("$name window is focused", timeout = timeout) {
            val windows =
                try {
                    uiAutomation.windows
                } catch (e: Exception) {
                    emptyList()
                }
            windows.any { window -> window.isFocused && validator(window) }
        }
    }
}
