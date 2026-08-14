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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.compose.values.MotionTestValueKey
import platform.test.motion.compose.values.motionTestValues
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.after
import platform.test.motion.experimental.assertions.before
import platform.test.motion.experimental.assertions.comparison.FloatTolerance
import platform.test.motion.experimental.assertions.firstFrame
import platform.test.motion.experimental.assertions.lastFrame
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.always
import platform.test.motion.experimental.assertions.vocabulary.first
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isMonotonicallyIncreasing
import platform.test.motion.experimental.assertions.vocabulary.presence
import platform.test.motion.experimental.compose.assertions.codecs.satisfies
import platform.test.motion.experimental.compose.assertions.x
import platform.test.motion.experimental.compose.sugar.runComposeMotionTest
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.isAbsent
import platform.test.motion.experimental.timeseries.isPresent
import platform.test.motion.experimental.timeseries.recording.FrameSampler
import platform.test.motion.experimental.timeseries.requireValue

@RunWith(AndroidJUnit4::class)
class MotionCaptureTest {

    @Test
    fun record_emptyControl_samplesOneFrame() = runComposeMotionTest {
        setContent {}
        val ts = record(sampling = {}) {}
        assertThat(ts.frameCount).isEqualTo(1)
    }

    @Test
    fun record_capturesPositionOverTime() = runComposeMotionTest {
        val position = FeatureKey<Offset>("position")
        var xOffset by mutableStateOf(0.dp)

        setContent {
            Box(
                Modifier.offset { IntOffset(xOffset.roundToPx(), 0) }
                    .testTag("box")
                    .requiredSize(10.dp)
            )
        }

        val ts =
            record(
                sampling = {
                    onNode(hasTestTag("box")) { feature(position) { it.boundsInRoot.topLeft } }
                }
            ) {
                // Record initial baseline frame at 0.dp
                awaitNextFrame()

                xOffset = 10.dp
                awaitNextFrame()

                xOffset = 20.dp
                awaitNextFrame()
            }

        assertThat(ts.frameCount).isEqualTo(3)

        assertThat(ts).satisfies {
            val posX = signal(position).x()

            val pixelTolerance = FloatTolerance(1f)
            expect(posX).at(firstFrame).isEqualTo(0f)
            expect(posX)
                .at(firstFrame + 1)
                .isEqualTo(with(density) { 10.dp.toPx() }, comparison = pixelTolerance)
            expect(posX)
                .at(lastFrame)
                .isEqualTo(with(density) { 20.dp.toPx() }, comparison = pixelTolerance)
            expect(posX).isMonotonicallyIncreasing(strict = true)
        }
    }

    @Test
    fun missingRoot_failsWithClearMessage() = runComposeUiTest {
        val motion = createMotionCapture()
        setContent { Box(Modifier.testTag("box")) }

        val e =
            assertFailsWith<IllegalStateException> {
                motion.record(sampling = {}) { awaitNextFrame() }
            }
        assertThat(e).hasMessageThat().contains("MotionCapture.Root")
    }

    @Test
    fun absentNode_recordsAbsent() = runComposeMotionTest {
        var show by mutableStateOf(false)
        val densityScale = density.density
        setContent { if (show) Box(Modifier.testTag("late").requiredSize(10.dp)) }

        val width = FeatureKey<Float>("width")
        val ts =
            record(
                sampling = {
                    onNode(hasTestTag("late")) { feature(width) { it.size.width.toFloat() } }
                }
            ) {
                awaitFrames(2)
                show = true
                awaitIdle(timeout = 3.seconds)
            }

        // Direct TimeSeries inspection
        val widthPoints = ts.dataPoints(width)
        assertThat(widthPoints[0].isAbsent()).isTrue()
        assertThat(widthPoints[1].isAbsent()).isTrue()
        assertThat(widthPoints.last().isPresent()).isTrue()

        assertThat(ts).satisfies {
            val presence = signal(width).presence()
            val appears = on(presence).first("appears") { it }
            before(appears - 1) { expect(presence).always { !it } }
            after(appears) {
                expect(signal(width))
                    .isAlwaysEqualTo(10f * densityScale, comparison = FloatTolerance(0.51f))
            }
        }
    }

    @Test
    fun record_virtualSecondsAreFastInRealTime() = runComposeMotionTest {
        val animatedValue = MotionTestValueKey<Float>("exportedV")
        var go by mutableStateOf(false)

        setContent {
            val animated by
                animateFloatAsState(
                    targetValue = if (go) 2000f else 0f,
                    animationSpec = tween(durationMillis = 2000, easing = LinearEasing),
                )
            Box(Modifier.motionTestValues { animated exportAs animatedValue })
        }

        val startMillis = System.currentTimeMillis()
        val ts =
            record(sampling = { motionTestValueFeature(animatedValue) }) {
                go = true
                awaitDelay(2.seconds)
            }
        val wallMillis = (System.currentTimeMillis() - startMillis)

        assertThat(ts.frameCount).isEqualTo(126) // 2000ms / 16ms + 1 (frame 0 at 0ms)
        assertThat(ts.frameTimes.last().milliseconds).isEqualTo(2000L)
        // Linear 1px/ms from the anchor frame at t=16: value(t) = t - 16.
        assertThat(ts.dataPoints(animatedValue.featureKey).last().requireValue()).isEqualTo(1984f)
        assertThat(wallMillis).isLessThan(20_000)
    }

    @Test
    fun record_canRunRepeatedlyOnTheSameCapture() = runComposeMotionTest {
        val exported = MotionTestValueKey<Float>("exported")
        val virtualTime = FeatureKey<Long>("virtualTime")
        var value by mutableStateOf(1f)

        setContent {
            val composedValue = value
            Box(
                Modifier.testTag("box").requiredSize(10.dp).motionTestValues {
                    composedValue exportAs exported
                }
            )
        }

        val sampler =
            FrameSampler<MotionCaptureRoot> {
                motionTestValueFeature(exported)
                feature(virtualTime) { mainClock.currentTime }
            }

        val oneStartTime = mainClock.currentTime
        val one = record(sampler) { awaitFrames(3) }
        val twoStartTime = mainClock.currentTime
        value = 5f
        val two = record(sampler) { awaitFrames(3) }
        val endTime = mainClock.currentTime

        // Both recordings start at relative t=0 with full cadence.
        assertThat(one.frameTimes.map { it.milliseconds }).containsExactly(0L, 16L, 32L).inOrder()
        assertThat(one.dataPoints(virtualTime).map { it.requireValue() })
            .containsExactly(oneStartTime + 16L, oneStartTime + 32L, oneStartTime + 48L)
            .inOrder()

        assertThat(two.frameTimes.map { it.milliseconds }).containsExactly(0L, 16L, 32L).inOrder()
        // Without an opening waitForIdle, the second recording starts immediately on the next
        // frame step (16ms after twoStartTime) without skipping 16ms.
        assertThat(two.dataPoints(virtualTime).map { it.requireValue() })
            .containsExactly(twoStartTime + 16L, twoStartTime + 32L, twoStartTime + 48L)
            .inOrder()

        assertThat(twoStartTime).isEqualTo(oneStartTime + 48L)
        assertThat(endTime).isEqualTo(twoStartTime + 48L)

        // The second recording sees the state applied by its opening waitForIdle.
        assertThat(one.dataPoints(exported.featureKey).map { it.requireValue() })
            .containsExactly(1f, 1f, 1f)
        assertThat(two.dataPoints(exported.featureKey).map { it.requireValue() })
            .containsExactly(5f, 5f, 5f)
    }

    @Test
    fun record_animationStartedBeforeRecord_animatesAcrossFrames() = runComposeMotionTest {
        var targetValue by mutableStateOf(0.dp)
        val positionKey = FeatureKey<Offset>("pos")

        setContent {
            val animatedValue by animateDpAsState(targetValue = targetValue, label = "test")
            Box(Modifier.offset(x = animatedValue).testTag("box").requiredSize(10.dp))
        }

        // Trigger animation start right before recording
        targetValue = 64.dp

        val ts =
            record(
                sampling = {
                    onNode(hasTestTag("box")) { feature(positionKey) { it.boundsInRoot.topLeft } }
                }
            ) {
                awaitIdle()
            }

        assertThat(ts).satisfies {
            val posX = signal(positionKey).x()

            expect(posX).at(firstFrame).isEqualTo(0f)
            expect(posX).at(lastFrame).isEqualTo(with(density) { 64.dp.toPx() })
            expect(posX).isMonotonicallyIncreasing()
        }
    }
}
