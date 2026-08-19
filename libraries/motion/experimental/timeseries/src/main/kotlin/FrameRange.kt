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

import kotlin.time.Duration

/**
 * An inclusive range of frames within a single [TimeSeries].
 *
 * Enforces that both [start] and [endInclusive] belong to the exact same [TimeSeries] instance and
 * that [start] precedes or equals [endInclusive].
 *
 * @property start the starting frame of this range (inclusive)
 * @property endInclusive the ending frame of this range (inclusive)
 * @constructor creates a frame range spanning from [start] to [endInclusive]
 * @throws IllegalArgumentException if frames belong to different time series or if [start] follows
 *   [endInclusive]
 */
data class FrameRange(override val start: Frame, override val endInclusive: Frame) :
    ClosedRange<Frame> {
    init {
        requireSameTimeSeries(start, endInclusive)
        require(start.index <= endInclusive.index) {
            "invalid frame range: start $start is after end $endInclusive"
        }
    }

    internal val series: TimeSeries
        get() = start.series

    /** First frame of this range (inclusive). */
    val firstFrame: Frame
        get() = start

    /** Last frame of this range (inclusive). */
    val lastFrame: Frame
        get() = endInclusive

    /** Total number of frames contained within this range, inclusive of start and end. */
    val frameCount: Int
        get() = endInclusive.index - start.index + 1

    /**
     * Total elapsed duration between [start] and [endInclusive] frame timestamps.
     *
     * Note that this measures the time elapsed between the start of the first frame and the start
     * of the last frame, excluding the implicit visual duration of the final frame itself.
     */
    val duration: Duration
        get() = endInclusive.time - start.time

    /**
     * Returns the [Frame] at 0-based [index] relative to the start of this range.
     *
     * @param index 0-based offset from [firstFrame]
     * @return the frame at the specified index within this range
     * @throws IllegalArgumentException if [index] is outside `0 until frameCount`
     */
    operator fun get(index: Int): Frame {
        require(index in 0 until frameCount) {
            "Frame index $index out of bounds 0 until $frameCount in $this"
        }
        return series.frame(start.index + index)
    }

    /**
     * Returns `true` if [other] is entirely contained within this range.
     *
     * @param other candidate sub-range to check
     * @return `true` if both [other]'s start and end frames fall within this range, or `false`
     *   otherwise
     */
    operator fun contains(other: FrameRange): Boolean =
        other.start in this && other.endInclusive in this

    /** An ordered list of every [Frame] in this range from [start] to [endInclusive]. */
    val frames: List<Frame>
        get() = (start.index..endInclusive.index).map { Frame(series, it) }

    override fun toString(): String =
        "frames ${start.index}..${endInclusive.index} ($start..$endInclusive)"
}
