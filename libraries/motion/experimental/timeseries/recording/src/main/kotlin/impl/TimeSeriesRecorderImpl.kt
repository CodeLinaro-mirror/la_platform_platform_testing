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

package platform.test.motion.experimental.timeseries.recording.impl

import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.recording.TimeSeriesRecorder

/**
 * Implementation of [TimeSeriesRecorder] capturing columnar feature samples of [root] according to
 * [plan].
 *
 * Maintains parallel mutable buffers for each feature in the plan, appending a data point for every
 * feature on each call to [sampleFrame].
 *
 * @param R the root subject under test type
 * @property root the subject under test instance evaluated on each frame
 * @property plan the compiled feature sampling plan
 * @constructor creates a new recorder instance for [root] and [plan]
 */
internal class TimeSeriesRecorderImpl<R>(private val root: R, private val plan: SamplingPlan<R>) :
    TimeSeriesRecorder<R> {

    private val frameTimes = mutableListOf<RecordingTime>()
    private val columns: Map<FeatureKey<*>, MutableList<DataPoint<*>>> = plan.associate {
        it.key to mutableListOf()
    }

    /** Total number of frames recorded so far. */
    val frameCount: Int
        get() = frameTimes.size

    override fun sampleFrame(frameTime: RecordingTime) {
        require(frameTimes.isEmpty() || frameTime > frameTimes.last()) {
            "frame times must be strictly increasing " + "($frameTime after ${frameTimes.last()})"
        }
        frameTimes += frameTime
        plan.forEach { entry -> columns.getValue(entry.key) += entry.sample(root) }
    }

    override fun toTimeSeries(): TimeSeries {
        require(frameTimes.isNotEmpty()) { "no frames recorded" }
        val features = columns.mapValues { it.value.toList() }
        return TimeSeries(frameTimes.toList(), features)
    }
}
