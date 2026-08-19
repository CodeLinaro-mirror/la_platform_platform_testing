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

package platform.test.motion.experimental.compose

import androidx.compose.ui.geometry.Offset
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.RecordingTime

/**
 * Sampled state of an active touch pointer on a recorded frame.
 *
 * Captures the exact position and dispatch timestamp of a pointer event. When a gesture spans
 * multiple frames without moving, the position is carried forward until the pointer lifts.
 *
 * @property pointerId Android motion event pointer index/id
 * @property touchId unique identifier for this continuous touch interaction from down to up
 * @property position pointer coordinate relative to the root view
 * @property time virtual dispatch timestamp of the pointer event
 */
data class PointerPosition(
    val pointerId: Int,
    val touchId: Int,
    val position: Offset,
    val time: RecordingTime,
) {
    companion object {
        /** Feature key for recording all active [PointerPosition] samples on each frame. */
        val Key = FeatureKey<List<PointerPosition>>("PointerPosition")
    }
}
