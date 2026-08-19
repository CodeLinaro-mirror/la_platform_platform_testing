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
@file:SuppressLint("VisibleForTests")

package platform.test.motion.experimental.compose.impl

import android.annotation.MainThread
import android.annotation.SuppressLint
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.test.StandardTestDispatcher
import platform.test.motion.experimental.compose.RecordControlScope
import platform.test.motion.experimental.compose.awaitNextFrame
import platform.test.motion.experimental.compose.impl.MotionTestDriver.Companion.FRAME_DURATION_MILLIS
import platform.test.motion.experimental.timeseries.RecordingTime

/**
 * Orchestrates asynchronous test control coroutines, touch event dispatching, and synchronization
 * gates.
 *
 * @param motionTestDriver driver providing access to the test clock and UI thread execution
 * @param animationScope coroutine scope tied to the composed motion root
 * @param samplingRoot root context holding recording extensions
 * @param recordingTimeSource source for calculating virtual recording timestamps
 */
internal class RecordingController(
    private val motionTestDriver: MotionTestDriver,
    private val animationScope: CoroutineScope,
    private val samplingRoot: MotionCaptureRootImpl,
    private val recordingTimeSource: RecordingTimeSource,
) : RecordControlScope, DisposableHandle {

    private val dispatchScope =
        CoroutineScope(StandardTestDispatcher(motionTestDriver.mainClock.scheduler) + Job())

    private val gates = ArrayDeque<Gate>()
    private var lastFrameTime = recordingTimeSource.now()

    /**
     * Launches the test control block asynchronously on the test dispatcher.
     *
     * @param control control block to execute
     * @return deferred handle representing control block completion
     */
    fun runAsync(control: suspend RecordControlScope.() -> Unit): Deferred<Unit> {
        return dispatchScope.async { control() }
    }

    /**
     * Evaluates all registered synchronization gates against the completed frame.
     *
     * Must be called on the main UI thread after the frame has been sampled.
     */
    @MainThread
    fun onFrameCompleted() {
        lastFrameTime = recordingTimeSource.now()
        val iterator = gates.iterator()
        while (iterator.hasNext()) {
            val gate = iterator.next()
            try {
                if (gate.isOpen(lastFrameTime)) {
                    iterator.remove()
                    gate.continuation.resume(Unit)
                }
            } catch (e: Throwable) {
                iterator.remove()
                gate.continuation.resumeWithException(e)
            }
        }
    }

    private suspend fun awaitGate(isOpen: (frameTime: RecordingTime) -> Boolean) =
        suspendCancellableCoroutine { continuation ->
            Gate(isOpen, continuation).also { gate ->
                gates += gate
                continuation.invokeOnCancellation { gates.remove(gate) }
            }
        }

    override fun markFrame(name: String) {
        samplingRoot.frameMarksExtension.applyMark(name)
    }

    override suspend fun awaitFrames(count: Int) {
        require(count >= 0) { "awaitFrames($count)" }
        if (count == 0) return
        var remaining = count
        awaitGate { --remaining == 0 }
    }

    override suspend fun awaitDelay(duration: Duration) {
        val endTime = lastFrameTime + duration
        if (lastFrameTime >= endTime) return
        awaitGate { frameTime -> frameTime >= endTime }
    }

    override suspend fun awaitCondition(check: () -> Boolean) {
        if (check()) return
        awaitGate { check() }
    }

    override suspend fun awaitIdle(timeout: Duration) {
        val timedOutTime = lastFrameTime + timeout
        awaitGate { frameTime ->
            if (frameTime > timedOutTime) {
                throw AssertionError("awaitIdle: did not settle within $timeout")
            }

            !motionTestDriver.hasPendingWork()
        }
    }

    override suspend fun performTouchInputAsync(
        matcher: SemanticsMatcher,
        gestureControl: TouchInjectionScope.() -> Unit,
    ) {
        val touchDispatchJob = motionTestDriver.invokeOnUiThread {
            val mainClock = motionTestDriver.mainClock

            // Resolve the target and precompute the gesture's events on the UI thread:
            // node bounds and screen locations are live layout state, read serialized
            // with any main-thread mutator. The virtual clock does not move here.

            val node = motionTestDriver.onNode(matcher).fetchSemanticsNode()
            val root = node.root as ViewRootForTest
            val events = buildTouchEvents(node, root, gestureControl, mainClock.currentTime)

            dispatchScope.launch {
                val frameOffsetMillis = lastFrameTime.milliseconds % FRAME_DURATION_MILLIS
                require(frameOffsetMillis in 0 until FRAME_DURATION_MILLIS) {
                    "frameOffsetMillis out of bounds ($frameOffsetMillis)"
                }
                for (event in events) {
                    val nextFrameTime =
                        ((event.eventTime - frameOffsetMillis + FRAME_DURATION_MILLIS) /
                            FRAME_DURATION_MILLIS) * FRAME_DURATION_MILLIS + frameOffsetMillis

                    // Dispatch the motion event exactly 1ms before the next frame.
                    delay((nextFrameTime - mainClock.currentTime - 1).milliseconds)
                    motionTestDriver.invokeOnUiThread {
                        try {
                            samplingRoot.pointerInputExtension.onDispatchPointerEvent(event)
                            root.view.dispatchTouchEvent(event)
                        } finally {
                            event.recycle()
                        }
                    }
                }
            }
        }

        animationScope.launch {
            // Request frames while the gesture replays. Two reasons: the tight
            // withFrameMillis loop guarantees the next frame is scheduled exactly one
            // frame later (regular frame times), and without an awaiter, whether a frame
            // is produced at all would depend on accidental side effects (e.g. state
            // read only in measureAndLayout produces no frame otherwise).
            while (touchDispatchJob.isActive) {
                withFrameMillis {}
            }
        }

        touchDispatchJob.join()

        // The last event was dispatched 1ms before the next frame; await that frame.
        awaitNextFrame()
    }

    override fun dispose() {
        dispatchScope.cancel()
    }
}

private class Gate(
    val isOpen: (frameTime: RecordingTime) -> Boolean,
    val continuation: CancellableContinuation<Unit>,
)
