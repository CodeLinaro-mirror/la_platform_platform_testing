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

package platform.test.motion.experimental.assertions.extend

import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.Frame
import platform.test.motion.experimental.timeseries.FrameRange
import platform.test.motion.experimental.timeseries.isAbsent
import platform.test.motion.experimental.timeseries.isPresent

/**
 * A sample pairing a [Frame] with its corresponding [DataPoint].
 *
 * @property frame frame where the sample occurred
 * @property dataPoint sampled data point
 */
data class Sample<T, out D : DataPoint<T>>(val frame: Frame, val dataPoint: D)

/** Sample containing any [DataPoint] (present or absent). */
typealias DataPointSample<T> = Sample<T, DataPoint<T>>

/** Sample containing a guaranteed present [DataPoint.Value]. */
typealias ValueSample<T> = Sample<T, DataPoint.Value<T>>

/** List of data point samples. */
typealias Samples<T> = List<DataPointSample<T>>

/** List of present value samples. */
typealias ValueSamples<T> = List<ValueSample<T>>

/** Unwraps the underlying value from a [ValueSample]. */
val <T> ValueSample<T>.value: T
    get() = dataPoint.value

/**
 * Windowed view of a [Signal] restricting evaluation to a specific [FrameRange].
 *
 * @property signal underlying signal being viewed
 * @property window frame window defining the view bounds
 * @property requirePresent whether absent frames are treated as assertion failures
 */
class SignalView<T>
internal constructor(
    val signal: Signal<T>,
    val window: FrameRange,
    val requirePresent: Boolean = true,
) {

    internal fun withRequirePresent(requirePresent: Boolean) =
        SignalView(signal, window, requirePresent)

    /**
     * Returns the sampled [DataPoint] at [frame].
     *
     * @param frame target frame within [window]
     * @return sampled data point
     * @throws IllegalArgumentException if [frame] is outside [window]
     */
    operator fun get(frame: Frame): DataPoint<T> {
        require(frame in window) { "Frame[$frame] not in SignalView window[$window]" }
        return signal[frame]
    }

    /**
     * Returns all samples within [window], including absent samples.
     *
     * @return list of all samples in the window
     */
    fun samples(): Samples<T> = window.frames.map { Sample(it, signal[it]) }

    /**
     * Returns only the present samples within [window].
     *
     * @return list of present value samples
     */
    fun presentSamples(): ValueSamples<T> =
        window.frames
            .filter { frame -> signal[frame].isPresent() }
            .map { frame -> Sample(frame, signal[frame] as DataPoint.Value<T>) }

    /**
     * Returns all frames within [window] where the signal has no value ([DataPoint.Absent]).
     *
     * @return list of absent frames
     */
    fun absentFrames(): List<Frame> = window.frames.filter { frame -> signal[frame].isAbsent() }

    /**
     * Returns a human-readable description of this signal view.
     *
     * @return formatted description string
     */
    fun describe(): String = buildString {
        append("Signal '${signal.label}' over window $window")
        if (!requirePresent) {
            append(" (where present)")
        }
    }
}
