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

package platform.test.motion.experimental.compose.sugar

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import platform.test.motion.experimental.compose.MotionCapture
import platform.test.motion.experimental.compose.MotionCaptureRoot
import platform.test.motion.experimental.compose.RecordControlScope
import platform.test.motion.experimental.compose.createMotionCapture
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.recording.FrameSampler

fun runComposeMotionTest(block: suspend ComposeMotionTest.() -> Unit) = runComposeUiTest {
    ComposeMotionTestImpl(this).apply { block() }
}

interface ComposeMotionTest : ComposeUiTest {

    val motionCapture: MotionCapture

    fun record(
        sampling: FrameSampler<MotionCaptureRoot>,
        timeout: Duration = 30.seconds,
        control: suspend RecordControlScope.() -> Unit,
    ): TimeSeries
}

private class ComposeMotionTestImpl(private val composeUiTest: ComposeUiTest) :
    ComposeMotionTest, ComposeUiTest by composeUiTest {

    override val motionCapture = composeUiTest.createMotionCapture()

    override fun setContent(composable: @Composable (() -> Unit)) {
        composeUiTest.setContent { motionCapture.Root { composable() } }
    }

    override fun record(
        sampling: FrameSampler<MotionCaptureRoot>,
        timeout: Duration,
        control: suspend RecordControlScope.() -> Unit,
    ): TimeSeries = motionCapture.record(sampling, timeout, control)
}
