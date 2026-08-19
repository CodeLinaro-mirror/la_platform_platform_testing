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

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import platform.test.motion.experimental.compose.impl.MotionCaptureImpl
import platform.test.motion.experimental.compose.impl.createTestRuleMotionTestDriver
import platform.test.motion.experimental.compose.impl.createUiTestMotionTestDriver
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.recording.FrameSampler

/**
 * Entry point for capturing motion time-series data and animations in Jetpack Compose tests.
 *
 * Motion capture operates on a push model by controlling the Compose test clock, sweeping layout
 * traversals, and evaluating sampling plans on each frame. It integrates with existing Compose test
 * rules without requiring dedicated test fixtures or custom test harnesses.
 *
 * To record motion:
 * 1. Wrap the composable content under test in [Root].
 * 2. Call [record] with a sampling plan and control block.
 */
interface MotionCapture {

    /**
     * Layout-neutral container that wraps the composable hierarchy under test.
     *
     * Attaches the animation coroutine scope and enables motion test value collection. Does not
     * introduce additional layout or semantics nodes.
     *
     * Must be composed within the test's `setContent` before calling [record].
     *
     * @param content composable hierarchy to record
     */
    @Composable fun Root(content: @Composable () -> Unit)

    /**
     * Drives the Compose frame loop to record a [TimeSeries] according to [sampling] while
     * executing [control].
     *
     * Disables auto-advancing on the Compose test clock and steps frame by frame. On each frame
     * tick, layout traversals are executed, declared features are sampled, and active control gates
     * are evaluated. Recording finishes when the [control] coroutine completes.
     *
     * @param sampling sampling plan declaring feature extractors to evaluate on each frame
     * @param timeout maximum virtual duration allowed for the recording to complete
     * @param control coroutine orchestrating gestures, marks, and synchronization gates
     * @return recorded immutable time-series containing all sampled feature columns
     * @throws AssertionError if the recording does not finish within [timeout] of virtual time, or
     *   if [Root] was not composed prior to recording
     */
    fun record(
        sampling: FrameSampler<MotionCaptureRoot>,
        timeout: Duration = 30.seconds,
        control: suspend RecordControlScope.() -> Unit,
    ): TimeSeries
}

/**
 * Creates a [MotionCapture] instance backed by this [ComposeTestRule].
 *
 * @return new [MotionCapture] handle bound to the test rule
 */
fun ComposeTestRule.createMotionCapture(): MotionCapture {
    return MotionCaptureImpl(createTestRuleMotionTestDriver())
}

/**
 * Creates a [MotionCapture] instance backed by this [ComposeUiTest].
 *
 * @return new [MotionCapture] handle bound to the test environment
 */
fun ComposeUiTest.createMotionCapture(): MotionCapture {
    return MotionCaptureImpl(createUiTestMotionTestDriver())
}
