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

@file:OptIn(ExperimentalTestApi::class)

package platform.test.motion.experimental.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.compose.values.MotionTestValueKey
import platform.test.motion.compose.values.motionTestValues
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.lastFrame
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.compose.assertions.codecs.satisfies
import platform.test.motion.experimental.compose.sugar.runComposeMotionTest
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.requireValue

@RunWith(AndroidJUnit4::class)
class RecordControlScopeTest {

    @Test
    fun awaitFrames_recordsExactNumberOfFrames_andSteps16msGrid() = runComposeMotionTest {
        setContent {}

        val ts = record(sampling = {}) { awaitFrames(4) }

        assertThat(ts.frameCount).isEqualTo(4)
        assertThat(ts.frameTimes.map { it.milliseconds })
            .containsExactly(0L, 16L, 32L, 48L)
            .inOrder()
    }

    @Test
    fun awaitFrames_zero_recordsNoAdditionalFrames() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                awaitFrames(0)
                awaitFrames(2)
            }

        assertThat(ts.frameCount).isEqualTo(2)
        assertThat(ts.frameTimes.map { it.milliseconds }).containsExactly(0L, 16L).inOrder()
    }

    @Test
    fun awaitFrames_negative_throwsException() = runComposeMotionTest {
        setContent {}

        assertFailsWith<IllegalArgumentException> { record(sampling = {}) { awaitFrames(-1) } }
        assertThat(mainClock.autoAdvance).isTrue()
    }

    @Test
    fun awaitDelay_roundsUpToWholeFrames() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                awaitDelay(50.milliseconds) // ceil(50/16) = 4 frames
                markFrame("after50")
                awaitDelay(16.milliseconds) // ceil(16/16) = 1 frame
                markFrame("after16")
                awaitNextFrame()
            }

        assertThat(ts.frameTimes.map { it.milliseconds })
            .containsExactly(0L, 16L, 32L, 48L, 64L, 80L, 96L)
            .inOrder()
        assertThat(ts.firstMarkedFrame("after50")?.time?.milliseconds).isEqualTo(80L)
        assertThat(ts.firstMarkedFrame("after16")?.time?.milliseconds).isEqualTo(96L)
    }

    @Test
    fun awaitDelay_zero_doesNotAdvanceFrames() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                awaitDelay(0.milliseconds)
                awaitFrames(2)
            }

        assertThat(ts.frameCount).isEqualTo(2)
    }

    @Test
    fun awaitCondition_evaluatesConditionOnceImmediately_andOncePerFrameUntilSatisfied() =
        runComposeMotionTest {
            setContent {}

            var framesChecked = 0

            val ts =
                record(sampling = {}) {
                    // Condition that is already true passes immediately on frame 0 without
                    // advancing frames
                    awaitCondition { true }

                    // Condition waiting for frame advancement
                    awaitCondition {
                        framesChecked++
                        framesChecked == 4
                    }
                }

            assertThat(framesChecked).isEqualTo(4)
            // 3 frames recorded (frame 0, 1, 2) when condition is satisfied on frame 2
            assertThat(ts.frameCount).isEqualTo(3)
        }

    @Test
    fun awaitIdle_settlesAfterPlainStateWrite() = runComposeMotionTest {
        val widthKey = FeatureKey<Int>("width")
        var size by mutableStateOf(10.dp)

        setContent { Box(Modifier.testTag("box").requiredSize(size, 10.dp)) }

        val ts =
            record(
                sampling = { onNode(hasTestTag("box")) { feature(widthKey) { it.size.width } } }
            ) {
                awaitNextFrame()
                size = 30.dp
                awaitIdle()
            }

        assertThat(ts).satisfies {
            val expectedWidth = with(density) { 30.dp.roundToPx() }
            expect(signal(widthKey)).at(lastFrame).isEqualTo(expectedWidth)
        }
    }

    @Test
    fun awaitIdle_settlesAfterLayoutOnlyInvalidation() = runComposeMotionTest {
        val exportedXOffset = MotionTestValueKey<Int>("exportedXOffset")
        var offsetPx by mutableStateOf(0)

        setContent {
            Box(
                Modifier.testTag("box")
                    .layout { measurable, constraints ->
                        val readOffset = offsetPx
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.placeRelative(readOffset, 0)
                        }
                    }
                    .motionTestValues { offsetPx exportAs exportedXOffset }
            )
        }

        val ts =
            record(sampling = { motionTestValueFeature(exportedXOffset) }) {
                awaitNextFrame()
                offsetPx = 100
                awaitIdle()
            }

        assertThat(ts.dataPoints(exportedXOffset.featureKey).last().requireValue()).isEqualTo(100)
    }

    @Test
    fun awaitIdle_timesOutLoudlyWhenInfiniteWorkRemains() = runComposeMotionTest {
        var runInfiniteAnim by mutableStateOf(false)

        setContent {
            LaunchedEffect(runInfiniteAnim) {
                while (runInfiniteAnim) {
                    withFrameNanos {}
                }
            }
        }

        val error =
            assertFailsWith<AssertionError> {
                record(sampling = {}) {
                    runInfiniteAnim = true
                    awaitIdle(timeout = 100.milliseconds)
                }
            }

        assertThat(error).hasMessageThat().contains("did not settle within 100ms")
        assertThat(mainClock.autoAdvance).isTrue()
    }

    @Test
    fun timeout_failsInVirtualTime_andRestoresClockConfig() = runComposeMotionTest {
        setContent {}

        val startNanos = System.nanoTime()
        val e =
            assertFailsWith<AssertionError> {
                record(timeout = 10.seconds, sampling = {}) { awaitCondition { false } }
            }
        val wallMillis = (System.nanoTime() - startNanos) / 1_000_000

        assertThat(e).hasMessageThat().contains("did not complete within 10s")
        assertThat(wallMillis).isLessThan(2_000)
        assertThat(mainClock.autoAdvance).isTrue()
    }

    @Test
    fun controlBlockFailure_propagatesFromRecord() = runComposeMotionTest {
        setContent {}

        val e =
            assertFailsWith<IllegalStateException> {
                record(sampling = {}) {
                    awaitNextFrame()
                    error("failed in control")
                }
            }
        assertThat(e).hasMessageThat().contains("failed in control")
        assertThat(mainClock.autoAdvance).isTrue()
    }
}
