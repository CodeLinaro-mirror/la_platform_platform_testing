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

package platform.test.motion.experimental.timeseries.recording

import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.recording.impl.TimeSeriesRecorderImpl
import platform.test.motion.experimental.timeseries.recording.impl.createSamplingPlan

/**
 * Stateful recorder that samples a subject under test of type [R] across time to produce a
 * [TimeSeries].
 *
 * Recordings are driven by calling [sampleFrame] on each rendered or simulated frame. Once
 * recording concludes, [toTimeSeries] freezes and returns the collected data as an immutable
 * [TimeSeries].
 *
 * @param R the subject under test type
 */
interface TimeSeriesRecorder<R> {
    /**
     * Records a single frame sample of the subject under test at the given [frameTime].
     *
     * Requires [frameTime] to be strictly increasing relative to previous recorded frames.
     *
     * @param frameTime timestamp for the current frame
     * @throws IllegalArgumentException if [frameTime] does not strictly succeed the previous frame
     *   timestamp
     */
    fun sampleFrame(frameTime: RecordingTime)

    /**
     * Builds and returns an immutable [TimeSeries] containing all recorded frames and features.
     *
     * @return immutable [TimeSeries] representing the full recording
     * @throws IllegalArgumentException if no frames were recorded
     */
    fun toTimeSeries(): TimeSeries
}

/**
 * Creates a new [TimeSeriesRecorder] configured to observe [root] according to the feature rules in
 * [sampling].
 *
 * Compiles the sampling plan immediately, verifying that all declared feature keys and names are
 * unique.
 *
 * @param R the root subject under test type
 * @param root the target subject instance sampled on each frame
 * @param sampling the sampler specification defining feature extraction rules
 * @return active recorder ready to capture frames
 */
fun <R> createTimeSeriesRecorder(root: R, sampling: FrameSampler<R>): TimeSeriesRecorder<R> {
    return TimeSeriesRecorderImpl(root = root, plan = createSamplingPlan(sampling))
}
