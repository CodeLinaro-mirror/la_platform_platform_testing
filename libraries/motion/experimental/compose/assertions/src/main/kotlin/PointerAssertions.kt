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

package platform.test.motion.experimental.compose.assertions

import androidx.compose.ui.geometry.Offset
import platform.test.motion.experimental.assertions.EvaluationScope
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.first
import platform.test.motion.experimental.assertions.vocabulary.last
import platform.test.motion.experimental.assertions.vocabulary.map
import platform.test.motion.experimental.compose.PointerPosition
import platform.test.motion.experimental.timeseries.Frame
import platform.test.motion.experimental.timeseries.FrameRange
import platform.test.motion.experimental.timeseries.RecordingTime

/**
 * Derives a [Signal] for the specified [pointerId] across frames.
 *
 * Present on frames from when the pointer is pressed down through when it lifts up inclusive;
 * absent otherwise. If multiple touches for the pointer ID occur within the same frame, the newest
 * touch is selected.
 *
 * @param pointerId pointer ID to filter for
 * @return signal carrying the [PointerPosition] for the specified pointer ID
 */
fun EvaluationScope.pointer(pointerId: Int = 0): Signal<PointerPosition> =
    signal(PointerPosition.Key).map("pointer[$pointerId]") { positions ->
        positions.lastOrNull { it.pointerId == pointerId } ?: absent()
    }

/**
 * Derives a [Signal] for a specific [touchId] representing a single continuous press interaction.
 *
 * @param touchId unique touch ID to filter for
 * @return signal carrying the [PointerPosition] for the specified touch ID
 */
fun EvaluationScope.touch(touchId: Int): Signal<PointerPosition> =
    signal(PointerPosition.Key).map("touch#$touchId") { positions ->
        positions.lastOrNull { it.touchId == touchId } ?: absent()
    }

/**
 * Derives a [Signal] of [Offset] coordinates in root view space from a pointer position signal.
 *
 * @return signal streaming pointer coordinates
 */
fun Signal<PointerPosition>.position(): Signal<Offset> = map("$label.position") { it.position }

/**
 * Derives a [Signal] of [RecordingTime] dispatch timestamps from a pointer position signal.
 *
 * @return signal streaming exact virtual dispatch timestamps
 */
fun Signal<PointerPosition>.sampleTime(): Signal<RecordingTime> = map("$label.time") { it.time }

// -------------------------------------------------------------------------------------
// Frame queries
// -------------------------------------------------------------------------------------

/**
 * Resolves the first [Frame] where [pointerId] is pressed down.
 *
 * Eagerly throws an exception if [pointerId] is never present in the evaluation window.
 *
 * @param pointerId pointer ID to search for
 * @return frame where the pointer was first pressed down
 */
fun EvaluationScope.downFrame(pointerId: Int = 0): Frame =
    on(signal(PointerPosition.Key)).first("downFrame(pointer $pointerId)") { positions ->
        positions.any { it.pointerId == pointerId }
    }

/**
 * Resolves the last [Frame] where [pointerId] is active before lifting up.
 *
 * Eagerly throws an exception if [pointerId] is never present in the evaluation window.
 *
 * @param pointerId pointer ID to search for
 * @return frame where the pointer lifted up
 */
fun EvaluationScope.upFrame(pointerId: Int = 0): Frame =
    on(signal(PointerPosition.Key)).last("upFrame(pointer $pointerId)") { positions ->
        positions.any { it.pointerId == pointerId }
    }

/**
 * Resolves the [FrameRange] spanning from when [pointerId] went down through when it lifted up.
 *
 * @param pointerId pointer ID to query
 * @return frame range from [downFrame] to [upFrame] inclusive
 */
fun EvaluationScope.touchRange(pointerId: Int = 0): FrameRange =
    downFrame(pointerId)..upFrame(pointerId)
