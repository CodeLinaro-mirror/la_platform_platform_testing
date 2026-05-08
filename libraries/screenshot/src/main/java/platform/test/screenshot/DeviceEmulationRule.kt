/*
 * Copyright 2022 The Android Open Source Project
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

package platform.test.screenshot

import android.app.UiAutomation
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.os.UserHandle
import android.view.Display
import android.view.View
import android.view.WindowManagerGlobal
import androidx.core.text.TextUtilsCompat
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assume
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Rule to be added to a screenshot test to simulate a device with the given [spec].
 *
 * This rule takes care of setting up the environment by:
 * - emulating a display size and density, taking the device orientation into account.
 * - setting the test app in dark/light mode.
 *
 * Important: This rule should usually be the first rule in your test, so that all the display and
 * app reconfiguration happens *before* your test starts doing any work, like launching an Activity.
 *
 * @see DeviceEmulationSpec
 */
class DeviceEmulationRule(private val spec: DeviceEmulationSpec) : TestRule {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val uiAutomation = instrumentation.uiAutomation
    private val isRoblectric = Build.FINGERPRINT.contains("robolectric")

    companion object {
        var prevDensity: Int? = -1
        var prevWidth: Int? = -1
        var prevHeight: Int? = -1
        var prevNightMode: Int? = UiModeManager.MODE_NIGHT_AUTO
        var prevFontScale: Float? = -1f
        var initialized: Boolean = false
    }

    override fun apply(base: Statement, description: Description): Statement {
        val skipDarkTheme: String =
            InstrumentationRegistry.getArguments().getString("skip-dark-theme", "unknown")

        // The statement which calls beforeTest() before running the test.
        return object : Statement() {
            override fun evaluate() {
                Assume.assumeFalse(
                    "Skipping test: ${description.displayName}, because skip-dark-theme is true.",
                    skipDarkTheme == "true" && spec.isDarkTheme,
                )
                beforeTest()
                base.evaluate()
            }
        }
    }

    private fun beforeTest() {
        // Emulate the display size, density and font scale.
        val display = spec.display
        val density = display.densityDpi
        val fontScale = spec.fontScale
        val width = spec.orientedWidth
        val height = spec.orientedHeight

        if (isRoblectric) {
            // For Robolectric tests use RuntimeEnvironment.setQualifiers until wm is shadowed
            // b/275751037  to address this issue.
            val runtimeEnvironment = Class.forName("org.robolectric.RuntimeEnvironment")
            val setQualifiers =
                runtimeEnvironment.getDeclaredMethod("setQualifiers", String::class.java)
            val scaledWidth = width * 160 / density
            val scaledHeight = height * 160 / density
            setQualifiers.invoke(
                null,
                buildString {
                    if (spec.locale != null) {
                        append("${spec.localeQualifier}-")

                        // Note: rtl only works is supportsRtl is specified by your test manifest
                        when (TextUtilsCompat.getLayoutDirectionFromLocale(spec.locale)) {
                            View.LAYOUT_DIRECTION_LTR -> append("ldltr-")
                            View.LAYOUT_DIRECTION_RTL -> append("ldrtl-")
                        }
                    }

                    append("w${scaledWidth}dp-")
                    append("h${scaledHeight}dp-")
                    append(if (spec.isDarkTheme) "night-" else "notnight-")
                    append("${density}dpi")
                },
            )
        } else {
            val curNightMode =
                if (spec.isDarkTheme) {
                    UiModeManager.MODE_NIGHT_YES
                } else {
                    UiModeManager.MODE_NIGHT_NO
                }

            if (initialized) {
                if (prevDensity != density) {
                    setDisplayDensity(density)
                }
                if (prevWidth != width || prevHeight != height) {
                    setDisplaySize(width, height)
                }
                if (prevNightMode != curNightMode) {
                    setNightMode(curNightMode)
                }
                if (prevFontScale != fontScale) {
                    setFontScale(fontScale)
                }
            } else {
                // Make sure that we are in natural orientation (rotation 0) before we set the
                // screen size.
                uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0)

                setDisplayDensity(density)
                setDisplaySize(width, height)
                setFontScale(fontScale)

                // Force the dark/light theme.
                setNightMode(curNightMode)

                // Make sure that all devices are in touch mode to avoid screenshot differences
                // in focused elements when in keyboard mode.
                instrumentation.setInTouchMode(true)

                // Set the initialization fact.
                initialized = true
            }
        }
    }

    private fun setDisplayDensity(density: Int) {
        val wm =
            WindowManagerGlobal.getWindowManagerService()
                ?: error("Unable to acquire WindowManager")
        wm.setForcedDisplayDensityForUser(Display.DEFAULT_DISPLAY, density, UserHandle.myUserId())
        prevDensity = density
    }

    private fun setDisplaySize(width: Int, height: Int) {
        val wm =
            WindowManagerGlobal.getWindowManagerService()
                ?: error("Unable to acquire WindowManager")
        wm.setForcedDisplaySize(Display.DEFAULT_DISPLAY, width, height)
        prevWidth = width
        prevHeight = height
    }

    private fun setNightMode(nightMode: Int) {
        val uiModeManager =
            InstrumentationRegistry.getInstrumentation()
                .targetContext
                .getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        uiModeManager.setApplicationNightMode(nightMode)
        prevNightMode = nightMode
    }

    private fun setFontScale(fontScale: Float) {
        uiAutomation.executeShellCommand("settings put system font_scale $fontScale")
        prevFontScale = fontScale
    }
}

/** The specification of a device display to be used in a screenshot test. */
data class DisplaySpec(
    val name: String,
    val naturalWidth: Int,
    val naturalHeight: Int,
    val densityDpi: Int,
)

/** The specification of a device emulation. */
data class DeviceEmulationSpec
@JvmOverloads
constructor(
    val display: DisplaySpec,
    val fontScale: Float = 1.0f,
    val isDarkTheme: Boolean = false,
    val isLandscape: Boolean = false,
    val locale: Locale? = null,
) {
    val localeQualifier: String?
        get() = locale?.run { "b+${toLanguageTag().replace("-", "+").substringBefore("+u+nu")}" }

    /** The width of the emulated device in pixels, taking orientation into account. */
    val orientedWidth: Int
        get() {
            val isPortraitNaturalPosition = display.naturalWidth < display.naturalHeight
            return if (isLandscape == isPortraitNaturalPosition) {
                display.naturalHeight
            } else {
                display.naturalWidth
            }
        }

    /** The height of the emulated device in pixels, taking orientation into account. */
    val orientedHeight: Int
        get() {
            val isPortraitNaturalPosition = display.naturalWidth < display.naturalHeight
            return if (isLandscape == isPortraitNaturalPosition) {
                display.naturalWidth
            } else {
                display.naturalHeight
            }
        }

    companion object {
        /**
         * Return a list of [DeviceEmulationSpec] for each of the [displays].
         *
         * If [isDarkTheme] is null, this will create a spec for both light and dark themes, for
         * each of the orientation.
         *
         * If [isLandscape] is null, this will create a spec for both portrait and landscape, for
         * each of the light/dark themes.
         */
        fun forDisplays(
            vararg displays: DisplaySpec,
            fontScale: Float = 1.0f,
            isDarkTheme: Boolean? = null,
            isLandscape: Boolean? = null,
        ): List<DeviceEmulationSpec> {
            return displays.flatMap { display ->
                buildList {
                    fun addDisplay(isLandscape: Boolean) {
                        if (isDarkTheme != true) {
                            add(
                                DeviceEmulationSpec(
                                    display,
                                    fontScale,
                                    isDarkTheme = false,
                                    isLandscape,
                                )
                            )
                        }

                        if (isDarkTheme != false) {
                            add(
                                DeviceEmulationSpec(
                                    display,
                                    fontScale,
                                    isDarkTheme = true,
                                    isLandscape,
                                )
                            )
                        }
                    }

                    if (isLandscape != true) {
                        addDisplay(isLandscape = false)
                    }

                    if (isLandscape != false) {
                        addDisplay(isLandscape = true)
                    }
                }
            }
        }
    }

    override fun toString(): String = buildString {
        // This string is appended to PNGs stored in the device, so let's keep it simple.
        append(display.name)
        if (fontScale != 1.0f) append("_${fontScale.toString().replace(".", "_")}")
        if (isDarkTheme) append("_dark")
        if (isLandscape) append("_landscape")
        if (locale != null) append("_${locale.toLanguageTag()}")
    }
}
