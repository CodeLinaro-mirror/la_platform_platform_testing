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

/**
 * Constructs a [DataPoint] by evaluating [block].
 *
 * [block] must call [CreateDataPointScope.absent] to produce a [DataPoint.Absent]. Otherwise, the
 * resulting value is wrapped in a [DataPoint.Value].
 *
 * @param T the type of the resulting data point value
 * @param block builder lambda producing the sampled value or calling [CreateDataPointScope.absent]
 * @return [DataPoint.Value] wrapping the evaluated value, or [DataPoint.Absent] if absent was
 *   signaled
 */
fun <T> DataPoint(block: CreateDataPointScope.() -> T): DataPoint<T> =
    try {
        DataPoint.Value(CreateDataPointScopeImpl.block())
    } catch (_: AbsentSignal) {
        DataPoint.Absent
    }

/**
 * Transforms this [DataPoint.Value.value] using [transform] if present.
 *
 * When invoked on [DataPoint.Absent], [DataPoint.Absent] is returned immediately without evaluating
 * [transform].
 *
 * @param U the source data point value type
 * @param T the transformed data point value type
 * @param transform transformation lambda evaluated on the contained value
 * @return the transformed [DataPoint], or [DataPoint.Absent] if this data point is absent or if
 *   [CreateDataPointScope.absent] was invoked
 */
fun <U, T> DataPoint<U>.map(transform: CreateDataPointScope.(U) -> T): DataPoint<T> =
    if (this is DataPoint.Value) value.toDataPoint(transform) else DataPoint.Absent

/**
 * Extracts a [DataPoint] from this receiver object using [transform].
 *
 * [transform] must call [CreateDataPointScope.absent] to produce a [DataPoint.Absent]. Otherwise,
 * the resulting value is wrapped in a [DataPoint.Value].
 *
 * @param V the source object type
 * @param T the extracted feature value type
 * @param transform extractor lambda converting the receiver into a feature value
 * @return [DataPoint.Value] holding the extracted value, or [DataPoint.Absent] if absent was
 *   signaled
 */
fun <V, T> V.toDataPoint(transform: CreateDataPointScope.(V) -> T): DataPoint<T> =
    try {
        DataPoint.Value(CreateDataPointScopeImpl.transform(this))
    } catch (_: AbsentSignal) {
        DataPoint.Absent
    }

/**
 * Receiver scope for creating and transforming [DataPoint] instances.
 *
 * Distinguishes between returning a valid `null` value of a nullable type `T?` as [DataPoint.Value]
 * versus calling [absent] to yield [DataPoint.Absent] when the subject cannot be sampled.
 */
sealed interface CreateDataPointScope {
    /** Aborts data point evaluation and yields [DataPoint.Absent]. */
    fun absent(): Nothing = throw AbsentSignal()
}

private object CreateDataPointScopeImpl : CreateDataPointScope

private class AbsentSignal : RuntimeException(null, null, false, false)
