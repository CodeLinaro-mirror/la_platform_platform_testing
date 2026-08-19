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
import kotlin.time.Duration.Companion.milliseconds

/**
 * An elapsed timestamp relative to the start of a recording.
 *
 * Implemented as an inlined value class wrapping a [Duration], providing typed time arithmetic and
 * millisecond-precision representations for frame time axes.
 */
@JvmInline
value class RecordingTime private constructor(private val elapsed: Duration) :
    Comparable<RecordingTime> {
    override fun toString() = "${elapsed.inWholeMilliseconds}ms"

    override fun compareTo(other: RecordingTime) = elapsed.compareTo(other.elapsed)

    /**
     * Adds an elapsed [duration] to this timestamp.
     *
     * @param duration duration to advance by
     * @return new timestamp offset forward by [duration]
     */
    operator fun plus(duration: Duration): RecordingTime = RecordingTime(elapsed + duration)

    /**
     * Computes the elapsed duration between [other] and this timestamp.
     *
     * @param other starting timestamp to subtract from this timestamp
     * @return duration elapsed between [other] and this timestamp
     */
    operator fun minus(other: RecordingTime): Duration = this.elapsed - other.elapsed

    /** Total elapsed time in whole milliseconds. */
    val milliseconds: Long
        get() = elapsed.inWholeMilliseconds

    companion object {
        /** Timestamp at the beginning of a recording (0ms). */
        val Zero = RecordingTime(Duration.ZERO)

        /**
         * Creates a [RecordingTime] from an elapsed time in [milliseconds].
         *
         * @param milliseconds elapsed milliseconds from recording start
         * @return new [RecordingTime] instance
         */
        fun fromMilliseconds(milliseconds: Long) = RecordingTime(milliseconds.milliseconds)
    }
}
