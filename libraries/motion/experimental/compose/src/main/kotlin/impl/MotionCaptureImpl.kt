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

@file:OptIn(ExperimentalCoroutinesApi::class)
@file:SuppressLint("VisibleForTests")

package platform.test.motion.experimental.compose.impl

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import platform.test.motion.compose.values.EnableMotionTestValueCollection
import platform.test.motion.experimental.compose.MotionCapture
import platform.test.motion.experimental.compose.MotionCaptureRoot
import platform.test.motion.experimental.compose.RecordControlScope
import platform.test.motion.experimental.compose.impl.extensions.FrameMarksExtension
import platform.test.motion.experimental.compose.impl.extensions.PointerInputExtension
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.recording.FrameSampler
import platform.test.motion.experimental.timeseries.recording.createTimeSeriesRecorder

/**
 * Default implementation of [MotionCapture] that coordinates recording through a
 * [MotionTestDriver].
 *
 * @param motionTestDriver driver abstracting Compose test rule interactions and UI thread execution
 */
internal class MotionCaptureImpl(private val motionTestDriver: MotionTestDriver) : MotionCapture {

    private var composeEffectScope: CoroutineScope? = null

    @Composable
    override fun Root(content: @Composable (() -> Unit)) {
        val coroutineScope = rememberCoroutineScope()
        DisposableEffect(Unit) {
            check(composeEffectScope == null) { "MotionCapture.Root {} is already attached" }
            composeEffectScope = coroutineScope
            onDispose { composeEffectScope = null }
        }
        EnableMotionTestValueCollection(content)
    }

    override fun record(
        sampling: FrameSampler<MotionCaptureRoot>,
        timeout: Duration,
        control: suspend RecordControlScope.() -> Unit,
    ): TimeSeries {

        val animationScope =
            checkNotNull(composeEffectScope) {
                "setContent must have composed MotionCapture.Root {} before calling record()."
            }

        val combinedSampling =
            FrameSampler.of(sampling, PointerInputExtension.Sampler, FrameMarksExtension.Sampler)

        return motionTestDriver.record(timeout, combinedSampling, control, animationScope)
    }
}

/**
 * Orchestrates the frame recording loop.
 *
 * Steps the Compose test clock, sweeps pending measure/layout passes, samples features on each
 * frame, and evaluates control gates until the control coroutine completes.
 *
 * @param timeout maximum virtual duration allowed for the recording
 * @param sampling declared feature sampling plan
 * @param control test control lambda driving gestures and synchronization
 * @param animationScope coroutine scope tied to [MotionCapture.Root] composition
 * @return recorded time-series containing all sampled feature columns
 */
private fun MotionTestDriver.record(
    timeout: Duration,
    sampling: FrameSampler<MotionCaptureRoot>,
    control: suspend RecordControlScope.() -> Unit,
    animationScope: CoroutineScope,
): TimeSeries {
    val recordingTimeSource = RecordingTimeSourceImpl(mainClock)

    val samplingRoot =
        MotionCaptureRootImpl(motionTestDriver = this, timeSource = recordingTimeSource)
    val recorder = createTimeSeriesRecorder(root = samplingRoot, sampling = sampling)

    val controller =
        RecordingController(
            motionTestDriver = this,
            animationScope,
            samplingRoot,
            recordingTimeSource,
        )

    val wasAutoAdvance = mainClock.autoAdvance
    mainClock.autoAdvance = false
    try {
        val controlJob = controller.runAsync(control)
        val timedOutTime = recordingTimeSource.now() + timeout

        // Let the control block run its pre-first-frame part (marks, state flips,
        // first input events) — their effects belong to the first recorded frame.
        invokeOnUiThread { mainClock.scheduler.runCurrent() }

        do {
            if (recordingTimeSource.now() > timedOutTime) {
                throw AssertionError("record did not complete within $timeout of virtual time")
            }
            invokeOnUiThread {
                Snapshot.sendApplyNotifications()
                mainClock.advanceTimeByFrame() // already on the UI thread: inline
                recordingTimeSource.maybeAcquireBaseTime()
                runPendingTraversals()

                // Sample all values now that composition finished and traversals have completed.
                // If screenshots are requested, they are *queued* now (as a DeferredScreenCapture),
                // but won't be captured until this block leaves the UI thread.
                recorder.sampleFrame(recordingTimeSource.now())
            }

            // Triggers the actual capture of the screenshots, on the test thread.
            // Hardware-rendering requires an unblocked main thread.
            samplingRoot.screenshotExtension.capturePendingScreenshots()

            invokeOnUiThread {
                // Evaluate all gates on the main thread, and run any unblocked controller work.
                controller.onFrameCompleted()
                mainClock.scheduler.runCurrent()
            }
        } while (!controlJob.isCompleted)

        controlJob.getCompleted() // rethrows a failed control block

        return recorder.toTimeSeries()
    } finally {
        mainClock.autoAdvance = wasAutoAdvance
        controller.dispose()
    }
}

/**
 * Triggers pending measure and layout passes on all active view roots.
 *
 * Ensures state reads occurring exclusively within measure/layout passes are processed and visible
 * to feature extractors on the current frame.
 */
private fun MotionTestDriver.runPendingTraversals() {
    onAllNodes(isRoot(), useUnmergedTree = true)
        .fetchSemanticsNodes(atLeastOneRootRequired = false)
        .map { it.root as ViewRootForTest }
        .filter { it.hasPendingMeasureOrLayout }
        .forEach { it.measureAndLayoutForTest() }
}
