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

package platform.test.motion.experimental.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.compose.values.MotionTestValueKey
import platform.test.motion.compose.values.motionTestValues
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.assertions.vocabulary.map
import platform.test.motion.experimental.compose.Screenshots.DebugScreenshot
import platform.test.motion.experimental.compose.assertions.codecs.satisfies
import platform.test.motion.experimental.compose.sugar.runComposeMotionTest
import platform.test.motion.experimental.timeseries.isPresent
import platform.test.motion.experimental.timeseries.requireValue

@RunWith(AndroidJUnit4::class)
class ScreenshotsTest {

    @Test
    fun captureSoftwareScreenshot_recordsImagePerFrame() = runComposeMotionTest {
        val viewportSize = IntSize(100, 80)

        setContent {
            Box(
                Modifier.testTag("box")
                    .requiredSize(with(density) { viewportSize.toSize().toDpSize() })
                    .background(Color.Blue)
            )
        }

        val ts =
            record(
                sampling = { captureDebugScreenshots(fidelity = Screenshots.Fidelity.Software) }
            ) {
                awaitFrames(3)
            }

        assertThat(ts.frameCount).isEqualTo(3)
        val screenshots = ts.dataPoints(DebugScreenshot)
        assertThat(screenshots).hasSize(3)
        screenshots.forEach { dp ->
            assertThat(dp.isPresent()).isTrue()
            val capture = dp.requireValue()
            assertThat(capture.width).isEqualTo(viewportSize.width)
            assertThat(capture.height).isEqualTo(viewportSize.height)
            assertThat(capture.imageBytes.size).isGreaterThan(0)

            val bitmap = capture.loadBitmap()
            assertThat(bitmap.width).isEqualTo(viewportSize.width)
            assertThat(bitmap.height).isEqualTo(viewportSize.height)
        }
    }

    @Test
    fun captureHardwareScreenshot_recordsLoadableImagesPerFrame() = runComposeMotionTest {
        val viewportSize = IntSize(100, 80)
        setContent {
            Box(
                Modifier.testTag("box")
                    .requiredSize(with(density) { viewportSize.toSize().toDpSize() })
                    .background(Color.Red)
            )
        }

        val ts =
            record(
                sampling = { captureDebugScreenshots(fidelity = Screenshots.Fidelity.Hardware) }
            ) {
                awaitFrames(3)
            }
        assertThat(ts.frameCount).isEqualTo(3)
        val screenshots = ts.dataPoints(DebugScreenshot)
        assertThat(screenshots).hasSize(3)
        screenshots.forEach { dp ->
            assertThat(dp.isPresent()).isTrue()
            val capture = dp.requireValue()
            assertThat(capture.width).isEqualTo(viewportSize.width)
            assertThat(capture.height).isEqualTo(viewportSize.height)
            assertThat(capture.imageBytes.size).isGreaterThan(0)

            val bitmap = capture.loadBitmap()
            assertThat(bitmap.width).isEqualTo(viewportSize.width)
            assertThat(bitmap.height).isEqualTo(viewportSize.height)
        }
    }

    @Test
    fun captureScreenshots_renderedColorMatchesSampledColorPerFrame() = runComposeMotionTest {
        val colors = listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow)
        var currentColor by mutableStateOf(colors.first())
        val exportedColorKey = MotionTestValueKey<Color>("exportedColor")

        setContent {
            Box(
                Modifier.testTag("colorBox")
                    .fillMaxSize()
                    .background(currentColor)
                    .motionTestValues { currentColor exportAs exportedColorKey }
            )
        }

        val ts =
            record(
                sampling = {
                    captureDebugScreenshots()
                    motionTestValueFeature(exportedColorKey)
                }
            ) {
                colors.forEach {
                    currentColor = it
                    awaitNextFrame()
                }
            }

        assertThat(ts.frameCount).isEqualTo(colors.size)

        assertThat(ts).satisfies {
            val colorFromImage = signal(DebugScreenshot).sampledPixel(0, 0)
            expect(colorFromImage).isEqualTo(signal(exportedColorKey.featureKey))
        }
    }
}

private fun Signal<ScreenCapture>.sampledPixel(x: Int, y: Int): Signal<Color> =
    map("sampled pixel@ $x,$y") {
        val buffer = IntArray(1)
        it.loadBitmap().readPixels(buffer = buffer, startX = 0, startY = 0, width = 1, height = 1)
        Color(buffer[0])
    }
