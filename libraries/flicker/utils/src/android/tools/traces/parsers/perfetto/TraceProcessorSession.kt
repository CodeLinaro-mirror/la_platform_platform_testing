/*
 * Copyright (C) 2025 The Android Open Source Project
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

@file:OptIn(
    androidx.benchmark.perfetto.ExperimentalPerfettoCaptureApi::class,
    androidx.benchmark.traceprocessor.ExperimentalTraceProcessorApi::class,
)

package android.tools.traces.parsers.perfetto

import android.tools.FLICKER_TAG
import android.tools.io.TraceType
import android.tools.withTracing
import android.util.Log
import androidx.benchmark.traceprocessor.PerfettoTrace
import androidx.benchmark.traceprocessor.TraceProcessor
import java.io.File
import java.io.FileOutputStream

typealias Row = Map<String, Any?>

interface TraceProcessorSession {
    fun <T> query(sql: String, predicate: (List<Row>) -> T): T

    companion object {
        @JvmStatic
        fun <T> loadPerfettoTrace(trace: ByteArray, predicate: (TraceProcessorSession) -> T): T {
            return withTracing("TraceProcessorSession#loadPerfettoTrace") {
                val traceFile = File.createTempFile(TraceType.PERFETTO.fileName, "")
                try {
                    FileOutputStream(traceFile).use { it.write(trace) }
                    val result =
                        TraceProcessor.runServer(
                            serverLifecycleManager = ShellServerLifecycleManager(),
                            eventCallback =
                                object : TraceProcessor.EventCallback {
                                    override fun onLoadTraceFailure(
                                        trace: PerfettoTrace,
                                        throwable: Throwable,
                                    ) {
                                        Log.e(FLICKER_TAG, "Unable to load trace", throwable)
                                        throw throwable
                                    }
                                },
                            tracer = TraceProcessor.Tracer(),
                        ) {
                            loadTrace(PerfettoTrace(traceFile.absolutePath)) {
                                predicate(TraceProcessorSessionImpl(this))
                            }
                        }
                    result
                } finally {
                    traceFile.delete()
                }
            }
        }
    }
}
