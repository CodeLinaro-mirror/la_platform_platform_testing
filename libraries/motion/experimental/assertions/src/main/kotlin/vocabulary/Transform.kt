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

package platform.test.motion.experimental.assertions.vocabulary

import kotlin.reflect.typeOf
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.extend.SignalScope
import platform.test.motion.experimental.assertions.extend.defineTransform
import platform.test.motion.experimental.assertions.extend.requireSignalScopeOfSameSeries
import platform.test.motion.experimental.timeseries.CreateDataPointScope
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.isAbsent
import platform.test.motion.experimental.timeseries.isPresent
import platform.test.motion.experimental.timeseries.requireValue
import platform.test.motion.experimental.timeseries.toDataPoint

/**
 * Transforms present sample values using [transform]. Absent samples remain absent.
 *
 * @param label human-readable identifier for the transformed signal
 * @param transform transformation applied to each present value
 * @return transformed signal streaming [R]
 */
inline fun <T, reified R> Signal<T>.map(
    label: String = "map(${this.label})",
    noinline transform: CreateDataPointScope.(T) -> R,
): Signal<R> = defineTransform {
    SignalScope(series, label, typeOf<R>()) { index ->
        get(index).takeIf { it.isPresent() }?.requireValue()?.toDataPoint(transform)
            ?: DataPoint.Absent
    }
}

/**
 * Returns a signal streaming `true` when a sample is present and `false` when absent.
 *
 * @return boolean signal indicating sample presence
 */
fun <T> Signal<T>.presence(): Signal<Boolean> = defineTransform {
    SignalScope(series, "presence($label)", typeOf<Boolean>()) { index ->
        DataPoint.Value(get(index).isPresent())
    }
}

/**
 * Shifts sample stream by [samples] frames forward (positive) or backward (negative).
 *
 * Samples shifted beyond the time series bounds evaluate to [DataPoint.Absent].
 *
 * @param samples frame offset to shift (positive moves values to later frames)
 * @param label human-readable identifier for the shifted signal
 * @return shifted signal
 */
fun <T> Signal<T>.shift(samples: Int, label: String): Signal<T> = defineTransform {
    SignalScope(series, label, type) { index ->
        val source = index - samples
        if (source in series.frameIndices) get(source) else DataPoint.Absent
    }
}

/**
 * Combines two signals frame-by-frame using [combine].
 *
 * If either signal is absent at a given frame, the result is [DataPoint.Absent].
 *
 * @param a first signal to zip
 * @param b second signal to zip
 * @param label human-readable identifier for the combined signal
 * @param combine combiner function invoked when both samples are present
 * @return zipped signal streaming [R]
 * @throws IllegalArgumentException if [a] and [b] do not belong to the same time series
 */
inline fun <A, B, reified R> zip(
    a: Signal<A>,
    b: Signal<B>,
    label: String = "zip(${a.label}, ${b.label})",
    noinline combine: CreateDataPointScope.(A, B) -> R,
): Signal<R> {
    val series = requireSignalScopeOfSameSeries(a, b)
    return SignalScope(series, label, typeOf<R>()) { index ->
        DataPoint {
            val aVal = a[index]
            val bVal = b[index]
            if (aVal.isAbsent() || bVal.isAbsent()) absent()
            combine(aVal.requireValue(), bVal.requireValue())
        }
    }
}

/**
 * Merges two signals frame-by-frame, prioritizing present values.
 *
 * If both signals are present at a frame, [onBothPresent] resolves the collision (defaults to
 * taking [a]).
 *
 * @param b second signal to merge
 * @param label human-readable identifier for the merged signal
 * @param onBothPresent resolver function invoked when both samples are present
 * @return merged signal streaming [T]
 * @throws IllegalArgumentException if [a] and [b] do not belong to the same time series
 */
fun <T> merge(
    a: Signal<T>,
    b: Signal<T>,
    label: String = "merge(${a.label}, ${b.label})",
    onBothPresent: CreateDataPointScope.(T, T) -> T = { first, _ -> first },
): Signal<T> {
    val series = requireSignalScopeOfSameSeries(a, b)
    return SignalScope(series, label, a.type) { index ->
        val aVal = a[index]
        val bVal = b[index]
        when {
            aVal.isPresent() && bVal.isPresent() ->
                DataPoint { onBothPresent(aVal.requireValue(), bVal.requireValue()) }
            aVal.isPresent() -> aVal
            bVal.isPresent() -> bVal
            else -> DataPoint.Absent
        }
    }
}
