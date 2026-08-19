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

package platform.test.motion.experimental.compose.impl.extensions

import android.view.MotionEvent
import android.view.MotionEvent.ACTION_CANCEL
import android.view.MotionEvent.ACTION_DOWN
import android.view.MotionEvent.ACTION_POINTER_DOWN
import android.view.MotionEvent.ACTION_POINTER_UP
import android.view.MotionEvent.ACTION_UP
import androidx.compose.ui.geometry.Offset
import platform.test.motion.experimental.compose.MotionCaptureRoot
import platform.test.motion.experimental.compose.PointerPosition
import platform.test.motion.experimental.compose.impl.MotionCaptureRootImpl
import platform.test.motion.experimental.compose.impl.RecordingTimeSource
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.recording.FrameSampler

/**
 * Extension tracking active touch pointers and dispatch timestamps during motion recording.
 *
 * Listens to dispatched [MotionEvent]s, tracks ongoing pointer positions, assigns unique touch IDs,
 * and yields [PointerPosition] sets on each frame sample.
 *
 * @param timeSource time source for converting event timestamps to [RecordingTime]
 */
internal class PointerInputExtension(private val timeSource: RecordingTimeSource) {

    private val activePointers = mutableListOf<ActivePointer>()
    private var nextTouchId = 0

    /**
     * Updates internal pointer state from a dispatched [MotionEvent].
     *
     * @param event motion event being dispatched to the view hierarchy
     */
    fun onDispatchPointerEvent(event: MotionEvent) {
        val action = event.actionMasked
        val eventTime = timeSource.virtualToRecordingTime(event.eventTime)

        if (action == ACTION_DOWN || action == ACTION_POINTER_DOWN) {
            val index = event.actionIndex
            val pointerId = event.getPointerId(index)
            activePointers.add(ActivePointer(pointerId, nextTouchId++, Offset.Zero, eventTime))
        }

        activePointers
            .filter { it.isOngoing }
            .forEach {
                val index = event.findPointerIndex(it.pointerId)
                require(index != -1) { "No pointer information in event for ongoing touch" }
                it.position = Offset(event.getX(index), event.getY(index))
                it.time = eventTime
            }

        if (action == ACTION_UP || action == ACTION_POINTER_UP) {
            val pointerId = event.getPointerId(event.actionIndex)
            activePointers.filter { it.pointerId == pointerId }.forEach { it.ended() }
        } else if (action == ACTION_CANCEL) {
            activePointers.forEach { it.ended() }
        }
    }

    /**
     * Captures the current set of active pointer positions for the frame sample and purges ended
     * touches.
     *
     * @return list of active [PointerPosition] samples
     */
    fun capturePointerPositions(): List<PointerPosition> {
        val positions = activePointers.map { it.toPointerPosition() }.toList()
        activePointers.removeIf { !it.isOngoing }
        return positions
    }

    companion object {
        /** Sampling plan extracting active pointer positions from [PointerInputExtension]. */
        val Sampler =
            FrameSampler<MotionCaptureRoot> {
                on({ (it as MotionCaptureRootImpl).pointerInputExtension }) {
                    feature(PointerPosition.Key) { it.capturePointerPositions() }
                }
            }
    }
}

/**
 * Mutable tracking state for a single active pointer interaction.
 *
 * @property pointerId Android motion event pointer ID
 * @property touchId unique identifier for this continuous touch
 * @property position current coordinate in root view coordinates
 * @property time virtual dispatch timestamp of the last update
 */
private class ActivePointer(
    val pointerId: Int,
    val touchId: Int,
    var position: Offset,
    var time: RecordingTime,
) {
    var isOngoing = true
        private set

    fun ended() {
        isOngoing = false
    }

    fun toPointerPosition() = PointerPosition(pointerId, touchId, position, time)
}
