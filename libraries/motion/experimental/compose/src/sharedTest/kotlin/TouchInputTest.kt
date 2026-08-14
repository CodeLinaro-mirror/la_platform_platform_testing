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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.after
import platform.test.motion.experimental.assertions.comparison.FloatTolerance
import platform.test.motion.experimental.assertions.firstFrame
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.always
import platform.test.motion.experimental.assertions.vocabulary.delta
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.assertions.vocabulary.map
import platform.test.motion.experimental.assertions.vocabulary.presence
import platform.test.motion.experimental.assertions.vocabulary.velocity
import platform.test.motion.experimental.compose.assertions.codecs.satisfies
import platform.test.motion.experimental.compose.assertions.downFrame
import platform.test.motion.experimental.compose.assertions.pointer
import platform.test.motion.experimental.compose.assertions.position
import platform.test.motion.experimental.compose.assertions.sampleTime
import platform.test.motion.experimental.compose.assertions.touch
import platform.test.motion.experimental.compose.assertions.touchRange
import platform.test.motion.experimental.compose.assertions.upFrame
import platform.test.motion.experimental.compose.assertions.y
import platform.test.motion.experimental.compose.sugar.runComposeMotionTest
import platform.test.motion.experimental.timeseries.FeatureKey

@RunWith(AndroidJUnit4::class)
class TouchInputTest {

    @Test
    fun performTouchInputAsync_dispatchesEventsToTargetComposable_frameAligned() =
        runComposeMotionTest {
            var yPointer by mutableStateOf(Float.NaN)
            val yPointerKey = FeatureKey<Float>("pointerY")

            setContent {
                Box(
                    Modifier.testTag("touchArea").requiredSize(100.dp).pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                                yPointer = event.changes.first().position.y
                            }
                        }
                    }
                )
            }

            val ts =
                record(sampling = { feature(yPointerKey) { yPointer } }) {
                    performTouchInputAsync(hasTestTag("touchArea")) {
                        down(Offset(50f, 50f))
                        repeat(6) { moveBy(Offset(0f, 10f)) }
                        up()
                    }
                    awaitFrames(3)
                }

            assertThat(ts).satisfies {
                val y = signal(yPointerKey)

                // down() affects the sample at the initial frame immediately
                expect(y).at(firstFrame).isEqualTo(50f)

                // Each moveBy dispatches one event per frame
                within(firstFrame + 1..firstFrame + 6) { expect(y.delta()).isAlwaysEqualTo(10f) }

                // Pointer position stays at the final value after gesture completion
                after(firstFrame + 7) { expect(y).wherePresent().isAlwaysEqualTo(110f) }
            }
        }

    @Test
    fun pointerPosition_tracksCoordinatesDuringGesture() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 50f))
                    repeat(5) { moveBy(Offset(0f, 10f)) }
                    up()
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            val fingerY = pointer(0).position().y()

            expect(fingerY).at(firstFrame).isEqualTo(50f)
            within(firstFrame + 1..firstFrame + 5) {
                expect(fingerY.delta()).wherePresent().isAlwaysEqualTo(10f)
            }
            expect(fingerY).at(firstFrame + 5).isEqualTo(100f)
        }
    }

    @Test
    fun pointerPosition_presenceActiveOnlyWhilePointerIsDown() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 50f))
                    repeat(3) { moveBy(Offset(0f, 10f)) }
                    up()
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            val up = firstFrame + 3

            within(firstFrame..up) { expect(pointer(0).presence()).always { it } }
            after(up + 1) { expect(pointer(0).presence()).always { !it } }
        }
    }

    @Test
    fun pointerPosition_recordsDispatchTimestampAtDown() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 50f))
                    up()
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            expect(pointer(0).sampleTime().map { it.milliseconds }).at(firstFrame).isEqualTo(0L)
        }
    }

    @Test
    fun pointerPosition_carriesForwardPosition_whenPointerIsHeldDownWithoutMotion() =
        runComposeMotionTest {
            setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

            val ts =
                record(sampling = {}) {
                    performTouchInputAsync(hasTestTag("touchArea")) {
                        down(Offset(50f, 50f))
                        moveBy(Offset(0f, 10f), delayMillis = 96) // 6 frames without input
                        up()
                    }
                    awaitFrames(2)
                }

            assertThat(ts).satisfies {
                val moveFrame = firstFrame + 6
                val fingerY = pointer(0).position().y()

                // Position and timestamp are carried forward during the stationary delay
                within(firstFrame until moveFrame) {
                    expect(fingerY).isAlwaysEqualTo(50f)
                    expect(pointer(0).sampleTime().map { it.milliseconds })
                        .isAlwaysEqualTo(0L, "timestamp stays at initial down dispatch")
                    expect(fingerY.velocity()).wherePresent().isAlwaysEqualTo(0f)
                }

                // Move frame reflects the new position and instantaneous velocity (10px / 0.016s)
                expect(fingerY).at(moveFrame).isEqualTo(60f)
                expect(fingerY.velocity())
                    .at(moveFrame)
                    .isEqualTo(10f / 0.016f, comparison = FloatTolerance(0.5f))
            }
        }

    @Test
    fun touchId_incrementsAcrossSeparateGestures() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 20f))
                    moveBy(Offset(0f, 10f))
                    up()
                }
                awaitFrames(3)
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 70f))
                    moveBy(Offset(0f, 10f))
                    up()
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            val first = firstFrame
            val second = firstFrame + 5

            // First press is touch(0) and second press is touch(1)
            within(first..first + 1) {
                expect(touch(0).position().presence()).always { it }
                expect(touch(1).position().presence()).always { !it }
            }
            within(second..second + 1) {
                expect(touch(0).position().presence()).always { !it }
                expect(touch(1).position().presence()).always { it }
            }

            expect(touch(0).position().y()).at(first).isEqualTo(20f)
            expect(touch(1).position().y()).at(second).isEqualTo(70f)
        }
    }

    @Test
    fun pointerPresence_isAbsentBetweenGestures() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 20f))
                    up()
                }
                awaitFrames(3)
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 70f))
                    up()
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            val first = firstFrame
            val second = firstFrame + 4

            // Pointer 0 is absent in the gap between the first up and the second down
            within(first + 1 until second) { expect(pointer(0).presence()).always { !it } }
        }
    }

    @Test
    fun downFrameAndUpFrame_resolveStartAndEndFramesOfGesture() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                awaitFrames(2)
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(Offset(50f, 20f))
                    repeat(3) { moveBy(Offset(0f, 10f)) }
                    up()
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            val down = firstFrame + 2
            val up = down + 3

            assertThat(downFrame(0)).isEqualTo(down)
            assertThat(upFrame(0)).isEqualTo(up)
            assertThat(touchRange(0)).isEqualTo(down..up)
        }
    }

    @Test
    fun pointerPosition_selectsNewestTouch_whenMultipleTouchesOccurInSameFrame() =
        runComposeMotionTest {
            setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

            val ts =
                record(sampling = {}) {
                    performTouchInputAsync(hasTestTag("touchArea")) {
                        down(Offset(50f, 20f))
                        up()
                        down(Offset(50f, 70f))
                        up()
                    }
                    awaitFrames(2)
                }

            assertThat(ts).satisfies {
                // Individual touches record their respective positions
                expect(touch(0).position().y()).at(firstFrame).isEqualTo(20f)
                expect(touch(1).position().y()).at(firstFrame).isEqualTo(70f)

                // pointer(0) reflects the newest touch in the frame
                expect(pointer(0).position().y()).at(firstFrame).isEqualTo(70f)
                after(firstFrame + 1) { expect(pointer(0).presence()).always { !it } }
            }
        }

    @Test
    fun pointerPosition_tracksMultiplePointersIndependently() = runComposeMotionTest {
        setContent { Box(Modifier.testTag("touchArea").requiredSize(100.dp)) }

        val ts =
            record(sampling = {}) {
                performTouchInputAsync(hasTestTag("touchArea")) {
                    down(0, Offset(20f, 20f))
                    down(1, Offset(80f, 80f))
                    moveBy(0, Offset(0f, 10f))
                    moveBy(1, Offset(0f, 10f))
                    up(0)
                    up(1)
                }
                awaitFrames(2)
            }

        assertThat(ts).satisfies {
            val first = pointer(0).position().y()
            val second = pointer(1).position().y()

            // Both pointers down at initial frame
            expect(first).at(firstFrame).isEqualTo(20f)
            expect(second).at(firstFrame).isEqualTo(80f)

            // Pointer 0 moves first; pointer 1 carries forward
            expect(first).at(firstFrame + 1).isEqualTo(30f)
            expect(second).at(firstFrame + 1).isEqualTo(80f)

            // Pointer 1 moves; pointer 0 lifts at 30f
            expect(first).at(firstFrame + 2).isEqualTo(30f)
            expect(second).at(firstFrame + 2).isEqualTo(90f)

            // Both pointers are absent after lifting
            after(firstFrame + 3) {
                expect(pointer(0).presence()).always { !it }
                expect(pointer(1).presence()).always { !it }
            }
        }
    }
}
