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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MainTestClock
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.Constraints
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.compose.values.MotionTestValueKey
import platform.test.motion.compose.values.motionTestValues
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.after
import platform.test.motion.experimental.assertions.comparison.FloatTolerance
import platform.test.motion.experimental.assertions.firstFrame
import platform.test.motion.experimental.assertions.lastFrame
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.delta
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysAtMost
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isMonotonicallyDecreasing
import platform.test.motion.experimental.assertions.vocabulary.isMonotonicallyIncreasing
import platform.test.motion.experimental.assertions.vocabulary.magnitude
import platform.test.motion.experimental.compose.assertions.codecs.satisfies
import platform.test.motion.experimental.compose.assertions.firstMarkedFrame
import platform.test.motion.experimental.compose.sugar.runComposeMotionTest
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.requireValue

@RunWith(AndroidJUnit4::class)
class RecordLoopContractTest {

    @Test
    fun framePhases_runInProductionOrder() = runComposeMotionTest {
        val operations = OperationLog(mainClock)
        var animate by mutableStateOf(false)
        val probe = FeatureKey<Int>("probe")

        setContent {
            val animatedWidth by
                animateFloatAsState(
                    targetValue = if (animate) 96f else 16f,
                    animationSpec = tween(durationMillis = 96, easing = LinearEasing),
                )
            // Deliberate composition read: every animation write must recompose here.
            println("reading $animatedWidth")
            SideEffect { operations.log("apply") }
            LaunchedEffect(animate) {
                if (animate) {
                    repeat(30) { withFrameMillis { operations.log("frame") } }
                }
            }
            Box(
                Modifier.testTag("box").layout { measurable, _ ->
                    operations.log("measure")
                    measurable.measure(Constraints.fixed(animatedWidth.roundToInt(), 10)).run {
                        layout(animatedWidth.roundToInt(), height) { place(0, 0) }
                    }
                }
            )
        }

        val series =
            record(
                sampling = {
                    onNode(hasTestTag("box")) {
                        feature(probe) { node ->
                            operations.log("sample")
                            node.size.width
                        }
                    }
                }
            ) {
                animate = true
                awaitFrames(12)
            }

        // Every frame produces exactly one sample.
        val log = operations.log
        val samples = log.filter { it.first == "sample" }
        assertThat(samples).hasSize(series.frameCount)

        // Group by virtual timestamp (== the frame time) and check phase order.
        val phaseOrder = listOf("frame", "apply", "measure", "sample")
        val groups = log.groupBy({ it.second }, { it.first })
        groups.values.forEach { phases ->
            assertThat(phases.map { phaseOrder.indexOf(it) }).isInOrder()
            // Phases never run twice within one frame in this scene.
            assertThat(phases).containsNoDuplicates()
        }

        // The animation ramp produces frames exercising the full pipeline.
        val fullGroups = groups.values.count { it.containsAll(phaseOrder) }
        assertThat(fullGroups).isAtLeast(4)
    }

    @Test
    fun controlWrites_landInExactlyTheNextSample() = runComposeMotionTest {
        val exported = MotionTestValueKey<Float>("exported")
        var value by mutableStateOf(0f)

        setContent {
            // Captured at composition time: the sample can only change through an
            // applied recomposition, not through a pull-based semantics read.
            val composedValue = value
            Box(Modifier.motionTestValues { composedValue exportAs exported })
        }

        val ts =
            record(sampling = { motionTestValueFeature(exported) }) {
                repeat(5) { i ->
                    value = (i + 1).toFloat()
                    awaitNextFrame()
                }
            }

        assertThat(ts.frameCount).isEqualTo(5)
        val values = ts.dataPoints(exported.featureKey).map { it.requireValue() }
        assertThat(values).containsExactly(1f, 2f, 3f, 4f, 5f).inOrder()
    }

    @Test
    fun layoutOnlyStateWrites_areMeasuredOnTheNextFrame() = runComposeMotionTest {
        val targetOffset = FeatureKey<Int>("targetOffset")
        val actualOffset = FeatureKey<Int>("actualOffset")

        var offset by mutableStateOf(0)

        setContent {
            Box(
                Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.placeRelative(offset, 0)
                        }
                    }
                    .testTag("box")
            )
        }

        val ts =
            record(
                sampling = {
                    feature(targetOffset) { offset }
                    onNode(hasTestTag("box")) {
                        feature(actualOffset) { it.positionInRoot.x.roundToInt() }
                    }
                }
            ) {
                awaitNextFrame()
                offset = 42
                awaitNextFrame()
            }

        assertThat(ts.dataPoints(targetOffset).map { it.requireValue() })
            .containsExactly(0, 42)
            .inOrder()
        assertThat(ts.dataPoints(actualOffset).map { it.requireValue() })
            .containsExactly(0, 42)
            .inOrder()
    }

    @Test
    fun animationRetarget_reAnchorsWithoutDiscontinuity() = runComposeMotionTest {
        val exported = MotionTestValueKey<Float>("exported")
        var expand by mutableStateOf(false)

        setContent {
            val animated by
                animateFloatAsState(
                    targetValue = if (expand) 160f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = LinearEasing),
                )
            Box(Modifier.motionTestValues { animated exportAs exported })
        }

        val ts =
            record(sampling = { motionTestValueFeature(exported) }) {
                expand = true
                awaitFrames(6)
                expand = false
                markFrame("retarget")
                awaitIdle()
            }

        assertThat(ts).satisfies {
            val animatedValue = signal(exported.featureKey)

            val retargetFrame = firstMarkedFrame("retarget")

            // Flip frame and anchor frame hold the initial value.
            expect(animatedValue).at(firstFrame).isEqualTo(0f)
            expect(animatedValue).at(firstFrame + 1).isEqualTo(0f)

            within(firstFrame + 1..retargetFrame) {
                expect(animatedValue).isMonotonicallyIncreasing(strict = true)
            }

            // The retarget frame still shows the OLD trajectory (1px/ms from its
            // anchor): animation callbacks precede the recomposition applying the
            // new target within the same frame.
            expect(animatedValue).at(retargetFrame).isEqualTo(80f)
            // Warm handoff: the new tween(160ms) from 80 to 0 starts at the retarget
            // frame's time, so one frame later it is already at 80 · (1 - 16/160).
            expect(animatedValue).at(retargetFrame + 1).isEqualTo(72f)
            // It ramps back monotonically and settles at the new target.
            after(retargetFrame) { expect(animatedValue).isMonotonicallyDecreasing(strict = true) }
            expect(animatedValue).at(lastFrame).isEqualTo(0f)

            // Continuity: no per-frame step may exceed one full frame of the fastest
            // ramp (1px/ms ⇒ 16px per frame).
            after(firstFrame + 1) { expect(animatedValue.delta().magnitude()).isAlwaysAtMost(16f) }
        }
    }

    @Test
    fun infiniteAnimations_areRecordable_awaitIdleReportsError() = runComposeMotionTest {
        val exportedPhase = MotionTestValueKey<Float>("exportedPhase")
        var run by mutableStateOf(false)
        var phase by mutableStateOf(0f)
        var awaitIdleFailure: Throwable? = null

        setContent {
            if (run) {
                LaunchedEffect(Unit) {
                    while (true) {
                        withFrameNanos { phase += 16f }
                    }
                }
            }
            Box(Modifier.motionTestValues { phase exportAs exportedPhase })
        }

        val ts =
            record(sampling = { motionTestValueFeature(exportedPhase) }) {
                run = true
                awaitFrames(6)
                awaitIdleFailure =
                    runCatching { awaitIdle(timeout = 50.milliseconds) }.exceptionOrNull()
            }

        assertThat(awaitIdleFailure).isInstanceOf(AssertionError::class.java)
        assertThat(awaitIdleFailure)
            .hasMessageThat()
            .contains("awaitIdle: did not settle within 50ms")

        // Despite awaitIdle failing, frames of the infinite animation were recorded
        assertThat(ts).satisfies {
            val signalPhase = signal(exportedPhase.featureKey)
            expect(signalPhase).at(firstFrame).isEqualTo(0f)
            within(firstFrame + 1..firstFrame + 5) {
                expect(signalPhase.delta()).isAlwaysEqualTo(16f, comparison = FloatTolerance(1f))
            }
        }
    }

    private class OperationLog(private val mainClock: MainTestClock) {
        val log = mutableListOf<Pair<String, Long>>()

        fun log(phase: String) {
            log.add(phase to mainClock.currentTime)
        }
    }
}
