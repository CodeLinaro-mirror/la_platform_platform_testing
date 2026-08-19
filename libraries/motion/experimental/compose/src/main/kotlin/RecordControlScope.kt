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

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Scope for controlling test execution, input dispatch, and synchronization during motion
 * recording.
 *
 * Provides primitives to advance the Compose test clock, perform asynchronous touch gestures,
 * attach semantic frame marks, and suspend execution until specific conditions or idle states are
 * reached.
 */
interface RecordControlScope {
    /**
     * Names the next recorded frame — its sample contains the effects of code run now.
     *
     * The name is recorded into the time-series feature column and can be resolved during
     * assertions (for example, `series.marked("touch-up")`). Several marks can name the same frame,
     * and a name may be used more than once across a recording.
     *
     * @param name semantic label identifying the upcoming frame
     */
    fun markFrame(name: String)

    /**
     * Performs touch input on the single node matching [matcher] and suspends until all its events
     * are dispatched, while the recorder keeps sampling frame by frame.
     *
     * The target is resolved — and the gesture's events are precomputed from its bounds — on the UI
     * thread when the gesture starts; [gestureControl] runs once, there. Zero or several matching
     * nodes fail the recording.
     *
     * Do NOT use the regular `performTouchInput`: it advances the compose clock itself, making it
     * impossible to record during the gesture. Events are dispatched 1ms before the frame they
     * precede — a `down()` at mark `m` affects the sample at `frame(m)`.
     *
     * @param matcher semantics matcher identifying the target node
     * @param gestureControl block defining the gesture using [TouchInjectionScope]
     * @throws AssertionError if zero or more than one node matches [matcher]
     */
    suspend fun performTouchInputAsync(
        matcher: SemanticsMatcher,
        gestureControl: TouchInjectionScope.() -> Unit,
    )

    /**
     * Waits until [count] further frames have been recorded.
     *
     * @param count number of frames to record before resuming. Must be non-negative.
     */
    suspend fun awaitFrames(count: Int)

    /**
     * Waits for [duration] of virtual time (rounded up to whole frames).
     *
     * @param duration virtual duration to wait
     */
    suspend fun awaitDelay(duration: Duration)

    /**
     * Waits until [check] returns true.
     *
     * Evaluated once immediately (on the control thread — an already-true condition does not cost a
     * frame), then once per recorded frame on the UI thread, right after sampling.
     *
     * @param check condition to evaluate after each frame
     */
    suspend fun awaitCondition(check: () -> Boolean)

    /**
     * Waits until compose has no pending work (recompositions, animations, layout).
     *
     * @param timeout timeout in virtual time
     * @throws AssertionError if Compose does not settle within [timeout]
     */
    suspend fun awaitIdle(timeout: Duration = 3.seconds)
}

suspend fun RecordControlScope.awaitNextFrame() = awaitFrames(1)
