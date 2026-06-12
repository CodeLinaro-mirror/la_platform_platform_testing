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

package android.tools.flicker.extractors

import android.tools.Timestamp
import android.tools.Timestamps
import android.tools.io.Reader
import android.tools.traces.surfaceflinger.Display
import android.tools.traces.surfaceflinger.LayerTraceEntry
import android.tools.traces.wm.Transition
import android.util.Log

object Utils {
    const val LOG_TAG = "FlickerExtractorUtils"

    fun interpolateStartTimestampFromTransition(transition: Transition, reader: Reader): Timestamp {

        val wmTrace = reader.readWmTrace() ?: error("Missing WM trace")
        val layersTrace = reader.readLayersTrace() ?: error("Missing layers trace")
        val transactionsTrace =
            reader.readTransactionsTrace() ?: error("Missing transactions trace")

        val lastWmEntryBeforeTransitionWasSentToShell =
            try {
                wmTrace.getEntryAt(transition.sendTime)
            } catch (e: Exception) {
                throw RuntimeException(
                    "Failed to get last WM entry before transition was sent to shell: $transition",
                    e,
                )
            }
        val lastWmEntryTs = lastWmEntryBeforeTransitionWasSentToShell.timestamp.bootTimeNanos

        val startTransactionAppliedTimestamp =
            transition.getStartTransaction(transactionsTrace)?.let {
                layersTrace.getEntryForTransaction(it).timestamp
            }

        if (startTransactionAppliedTimestamp != null) {
            require(startTransactionAppliedTimestamp.bootTimeNanos != 0L) {
                "Start transaction applied timestamp is missing system uptime"
            }
        }

        // If we don't have a startTransactionAppliedTimestamp it's likely because the start
        // transaction was merged into another transaction so we can't match the id, so we need to
        // fallback on the send time reported on the WM side.
        val bootTimeNanos = startTransactionAppliedTimestamp?.bootTimeNanos ?: lastWmEntryTs

        return Timestamps.from(bootTimeNanos, 0L, 0L)
    }

    fun interpolateFinishTimestampFromTransition(
        transition: Transition,
        reader: Reader,
        debugString: String? = null,
    ): Timestamp {
        val layersTrace = reader.readLayersTrace() ?: error("Missing layers trace")
        val wmTrace = reader.readWmTrace() ?: error("Missing WM trace")
        val transactionsTrace =
            reader.readTransactionsTrace() ?: error("Missing transactions trace")

        // There is a delay between when we flag that transition as finished with the CUJ tags
        // and when it is actually finished on the SF side. We try and account for that by
        // checking when the finish transaction is actually applied.
        // TODO: Figure out how to get the vSyncId that the Jank tracker actually gets to avoid
        //       relying on the transition and have a common end point.
        val finishTransactionAppliedTimestamp =
            transition.getFinishTransaction(transactionsTrace)?.let {
                layersTrace.getEntryForTransaction(it).timestamp
            }

        val bootTimeNanos: Long
        if (finishTransactionAppliedTimestamp == null) {
            // If we don't have a finishTransactionAppliedTimestamp it's likely because the finish
            // transaction was merged into another transaction so we can't match the id, so we need
            // to fallback on the finish time reported on the WM side.
            val wmEntryAtTransitionFinished =
                wmTrace.entries.firstOrNull { it.timestamp >= transition.finishTime }

            bootTimeNanos =
                wmEntryAtTransitionFinished?.timestamp?.bootTimeNanos
                    ?: transition.finishTime.bootTimeNanos
        } else {
            bootTimeNanos =
                (wmTrace.entries.firstOrNull { it.timestamp >= finishTransactionAppliedTimestamp }
                        ?: wmTrace.entries.last())
                    .timestamp
                    .bootTimeNanos
        }

        Log.d(LOG_TAG, "Interpolated finish timestamp for $transition to: elapsed $bootTimeNanos")
        return Timestamps.from(bootTimeNanos = bootTimeNanos)
    }

    fun getFullTimestampAt(layersTraceEntry: LayerTraceEntry, reader: Reader): Timestamp {
        val wmTrace = reader.readWmTrace() ?: error("Missing WM trace")

        val bootTimeNanos =
            (wmTrace.entries.firstOrNull { it.timestamp >= layersTraceEntry.timestamp }
                    ?: wmTrace.entries.last())
                .timestamp
                .bootTimeNanos

        return Timestamps.from(bootTimeNanos = bootTimeNanos)
    }

    fun getOnDisplayFor(layerTraceEntry: LayerTraceEntry): Display {
        val displays = layerTraceEntry.displays.filter { !it.isVirtual }
        require(displays.isNotEmpty()) { "Failed to get a display for provided entry" }
        val onDisplays = displays.filter { it.isOn }
        require(onDisplays.isNotEmpty()) { "No on displays found for entry" }
        require(onDisplays.size == 1) { "More than one on display found!" }
        return onDisplays.first()
    }
}
