/*
 * Copyright (C) 2024 The Android Open Source Project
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

class TimestampFactory(private val realTimestampFormatter: (Long) -> String = { it.toString() }) {
    private val empty by lazy { Timestamp(0L, realTimestampFormatter) }
    private val min by lazy { Timestamp(1L, realTimestampFormatter) }
    private val max by lazy { Timestamp(Long.MAX_VALUE, realTimestampFormatter) }

    fun min(): Timestamp = min

    fun max(): Timestamp = max

    fun empty(): Timestamp = empty

    fun from(
        bootTimeNanos: Long? = null,
        systemUptimeNanos: Long? = null,
        unixNanos: Long? = null,
    ): Timestamp {
        require(bootTimeNanos != null) { "Elapsed timestamp should be provided" }
        return Timestamp(bootTimeNanos, realTimestampFormatter)
    }

    fun from(
        bootTimeNanos: String? = null,
        systemUptimeNanos: String? = null,
        unixNanos: String? = null,
    ): Timestamp {
        return from(
            (bootTimeNanos ?: "0").toLong(),
            (systemUptimeNanos ?: "0").toLong(),
            (unixNanos ?: "0").toLong(),
        )
    }

    fun from(bootTimeNanos: Long, elapsedOffsetNanos: Long): Timestamp {
        return Timestamp(bootTimeNanos, realTimestampFormatter)
    }

    fun from(bootTimeNanos: String, elapsedOffsetNanos: String): Timestamp {
        val elapsedNanosLong = bootTimeNanos.toLong()
        return from(
            bootTimeNanos = elapsedNanosLong,
            unixNanos = elapsedNanosLong + elapsedOffsetNanos.toLong(),
        )
    }
}
