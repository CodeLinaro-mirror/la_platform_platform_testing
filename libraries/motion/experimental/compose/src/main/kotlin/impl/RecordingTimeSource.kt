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

package platform.test.motion.experimental.compose.impl

import androidx.compose.ui.test.MainTestClock
import platform.test.motion.experimental.timeseries.RecordingTime

/** Time source translating Compose [MainTestClock] virtual time into [RecordingTime] offsets. */
internal interface RecordingTimeSource {

    /** Returns the current [RecordingTime] relative to the recording base time. */
    fun now(): RecordingTime

    /**
     * Converts an absolute virtual timestamp in milliseconds to a relative [RecordingTime].
     *
     * @param virtualTimeMillis absolute virtual time in milliseconds
     * @return relative recording time offset
     */
    fun virtualToRecordingTime(virtualTimeMillis: Long): RecordingTime
}

/**
 * Implementation of [RecordingTimeSource] backed by [MainTestClock].
 *
 * @param clock Compose test clock
 * @param baseTime initial virtual time at recording start in milliseconds, or [BASE_TIME_UNSET] if
 *   not yet acquired
 */
internal class RecordingTimeSourceImpl(
    private val clock: MainTestClock,
    private var baseTime: Long = BASE_TIME_UNSET,
) : RecordingTimeSource {

    override fun now(): RecordingTime {
        if (baseTime == BASE_TIME_UNSET) return RecordingTime.Zero
        return RecordingTime.fromMilliseconds(clock.currentTime - baseTime)
    }

    override fun virtualToRecordingTime(virtualTimeMillis: Long): RecordingTime {
        if (baseTime == BASE_TIME_UNSET) return RecordingTime.Zero
        return RecordingTime.fromMilliseconds(virtualTimeMillis - baseTime)
    }

    /** Records the initial virtual timestamp from the clock if not already set. */
    fun maybeAcquireBaseTime() {
        if (baseTime == BASE_TIME_UNSET) {
            baseTime = clock.currentTime
        }
    }

    companion object {
        /** Sentinel value indicating that the initial base time has not yet been acquired. */
        const val BASE_TIME_UNSET = -1L
    }
}
