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

package platform.test.motion.experimental.compose.impl.extensions

import platform.test.motion.experimental.compose.FrameMarks
import platform.test.motion.experimental.compose.MotionCaptureRoot
import platform.test.motion.experimental.compose.impl.MotionCaptureRootImpl
import platform.test.motion.experimental.timeseries.recording.FrameSampler

/**
 * Extension managing semantic frame marks during motion recording.
 *
 * Collects marks applied via
 * [platform.test.motion.experimental.compose.RecordControlScope.markFrame] and drains them into the
 * [FrameMarks.Key] feature column when sampled.
 */
internal class FrameMarksExtension {

    private val pendingMarks = mutableSetOf<String>()

    /**
     * Registers a mark [name] to be attached to the next sampled frame.
     *
     * @param name mark label to attach
     */
    fun applyMark(name: String) {
        pendingMarks.add(name)
    }

    /**
     * Returns all pending marks for the current frame and clears the pending buffer.
     *
     * @return list of mark names attached to this frame
     */
    fun captureMarks(): List<String> {
        return pendingMarks.toList().also { pendingMarks.clear() }
    }

    companion object {
        /** Sampling plan extracting frame marks from [FrameMarksExtension]. */
        val Sampler =
            FrameSampler<MotionCaptureRoot> {
                on({ (it as MotionCaptureRootImpl).frameMarksExtension }) {
                    feature(FrameMarks.Key) { it.captureMarks() }
                }
            }
    }
}
