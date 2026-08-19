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

package platform.test.motion.experimental.timeseries

/**
 * Represents a single sampled frame in a [TimeSeries].
 *
 * A Frame is a lightweight pointer defined by its 0-based [index] within its parent [series].
 * Frames serve as the primary index for navigation and column lookups across recorded features.
 *
 * Frame instances belong to a specific [TimeSeries] by reference: comparisons and range operations
 * between frames belonging to different time series are rejected.
 *
 * @property series the parent time series this frame belongs to
 * @property index 0-based integer index of this frame within [series]
 * @constructor creates a frame pointer for [index] in [series]
 */
class Frame(internal val series: TimeSeries, val index: Int) : Comparable<Frame> {

    /** Timestamp at which this frame was recorded. */
    val time: RecordingTime
        get() = series.frameTimes[index]

    /**
     * Returns a frame advanced by [samples] relative to this frame.
     *
     * @param samples number of frames to advance
     * @return new frame offset by [samples]
     * @throws IllegalArgumentException if the target index is outside the bounds of [series]
     */
    operator fun plus(samples: Int): Frame = series.frame(index + samples)

    /**
     * Returns a frame moved backward by [samples] relative to this frame.
     *
     * @param samples number of frames to rewind
     * @return new frame offset backward by [samples]
     * @throws IllegalArgumentException if the target index is outside the bounds of [series]
     */
    operator fun minus(samples: Int): Frame = series.frame(index - samples)

    /**
     * Creates an inclusive [FrameRange] from this frame to [other].
     *
     * @param other end frame of the range (inclusive)
     * @return inclusive frame range `this..other`
     * @throws IllegalArgumentException if [other] belongs to a different [TimeSeries] or precedes
     *   this frame
     */
    operator fun rangeTo(other: Frame): FrameRange = FrameRange(this, other)

    /**
     * Creates a [FrameRange] starting at this frame up to, but excluding, [other].
     *
     * @param other exclusive end frame boundary
     * @return inclusive frame range spanning `this..(other - 1)`
     * @throws IllegalArgumentException if [other] belongs to a different [TimeSeries] or does not
     *   follow this frame
     */
    infix fun until(other: Frame): FrameRange = FrameRange(this, other - 1)

    override fun compareTo(other: Frame): Int {
        requireSameTimeSeries(this, other)
        return index.compareTo(other.index)
    }

    override fun equals(other: Any?): Boolean =
        other is Frame && other.series === series && other.index == index

    override fun hashCode(): Int = System.identityHashCode(series) * 31 + index

    override fun toString(): String = "frame $index ($time)"
}

/**
 * Asserts that both frames originate from the same [TimeSeries].
 *
 * @param a the first frame to compare
 * @param b the second frame to compare
 * @throws IllegalArgumentException if [a] and [b] belong to different [TimeSeries] instances
 */
fun requireSameTimeSeries(a: Frame, b: Frame) {
    require(a.series === b.series) {
        "Frames $a and $b belong to different TimeSeries (${a.series} vs ${b.series})"
    }
}
