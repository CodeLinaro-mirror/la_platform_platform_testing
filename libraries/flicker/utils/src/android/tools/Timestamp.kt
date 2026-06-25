/*
 * Copyright (C) 2023 The Android Open Source Project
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

package android.tools

import kotlin.math.max

/**
 * Represents a single timestamp.
 *
 * This is a generic object that is reused by both Flicker and Winscope and cannot access internal
 * Java/Android functionality
 */
data class Timestamp
internal constructor(
    val bootTimeNanos: Long = 0L,
    private val realTimestampFormatter: (Long) -> String,
) : Comparable<Timestamp> {
    val isMin = bootTimeNanos == 1L
    val isMax = bootTimeNanos == Long.MAX_VALUE

    val isEmpty = bootTimeNanos == 0L

    override fun toString(): String {
        if (isEmpty) {
            return "<NO TIMESTAMP>"
        }

        if (isMin) {
            return "TIMESTAMP.MIN"
        }

        if (isMax) {
            return "TIMESTAMP.MAX"
        }

        return buildString {
            append("Timestamp(")
            append("ELAPSED=${formatElapsedTimestamp(bootTimeNanos)}(${bootTimeNanos}ns)")
            append(")")
        }
    }

    operator fun minus(nanos: Long): Timestamp {
        val bootTimeNanos = max(this.bootTimeNanos - nanos, 0L)
        return Timestamp(bootTimeNanos, realTimestampFormatter)
    }

    operator fun minus(timestamp: Timestamp): Timestamp {
        val bootTimeNanos = this.bootTimeNanos - timestamp.bootTimeNanos
        return Timestamp(bootTimeNanos, realTimestampFormatter)
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Timestamp) {
            return false
        }
        return compareTo(other) == 0
    }

    override fun compareTo(other: Timestamp): Int {
        return this.bootTimeNanos.compareTo(other.bootTimeNanos)
    }

    override fun hashCode(): Int {
        return bootTimeNanos.hashCode()
    }

    companion object {
        @JvmStatic
        fun formatElapsedTimestamp(timestampNs: Long): String {
            var remainingNs = timestampNs
            val prettyTimestamp = StringBuilder()

            val timeUnitToNanoSeconds =
                mapOf(
                    "d" to DAY_AS_NANOSECONDS,
                    "h" to HOUR_AS_NANOSECONDS,
                    "m" to MINUTE_AS_NANOSECONDS,
                    "s" to SECOND_AS_NANOSECONDS,
                    "ms" to MILLISECOND_AS_NANOSECONDS,
                    "ns" to 1,
                )

            for ((timeUnit, ns) in timeUnitToNanoSeconds) {
                val convertedTime = remainingNs / ns
                remainingNs %= ns
                if (prettyTimestamp.isEmpty() && convertedTime == 0L) {
                    // Trailing 0 unit
                    continue
                }
                prettyTimestamp.append("$convertedTime$timeUnit")
            }

            if (prettyTimestamp.isEmpty()) {
                return "0ns"
            }

            return prettyTimestamp.toString()
        }
    }
}
