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

@file:OptIn(ExperimentalContracts::class)

package platform.test.motion.experimental.assertions.extend

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract
import kotlin.reflect.KType
import kotlin.reflect.typeOf
import kotlin.time.Duration
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.Frame
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.valueOrNull

/**
 * Defines a custom signal transformation.
 *
 * @param block transformation block executed in [SignalScope]
 * @return transformed [Signal]
 */
fun <T, R> Signal<T>.defineTransform(block: SignalScope<T>.() -> Signal<R>): Signal<R> {
    require(this is SignalScope)
    return block()
}

/**
 * Direct implementation of [Signal] bound to an underlying [TimeSeries].
 *
 * @property label human-readable identifier for the signal
 * @property type Kotlin [KType] of the signal values
 */
class SignalScope<T>
@PublishedApi
internal constructor(
    @PublishedApi internal val series: TimeSeries,
    override val label: String,
    override val type: KType,
    private val sampleAt: (Int) -> DataPoint<T>,
) : Signal<T> {

    @Suppress("UNCHECKED_CAST")
    private val cache: Array<DataPoint<T>?> =
        arrayOfNulls<DataPoint<*>>(series.frameCount) as Array<DataPoint<T>?>

    /**
     * Returns the sampled [DataPoint] at index [index].
     *
     * @param index frame index
     * @return sampled data point
     */
    operator fun get(index: Int): DataPoint<T> {
        val cached = cache[index]
        if (cached != null) return cached
        val computed = sampleAt(index)
        cache[index] = computed
        return computed
    }

    override operator fun get(frame: Frame): DataPoint<T> {
        return get(frame.index)
    }

    /**
     * Creates a [SignalScope] for type [T], capturing the reified [KType], derived from this
     * signal.
     *
     * @param label human-readable signal identifier
     * @param sampleAt sampler mapping frame index to data point
     * @return new [SignalScope] instance
     */
    inline fun <reified R> derivedSignal(label: String, noinline sampleAt: (Int) -> DataPoint<R>) =
        SignalScope(series, label, typeOf<R>(), sampleAt)
}

/**
 * Transforms this signal by applying [compute] over consecutive pairs `(v[i-1], v[i])`.
 *
 * The first sample (index 0) evaluates to [DataPoint.Absent].
 *
 * @param label human-readable identifier for the transformed signal
 * @param compute kernel function calculating the new sample value from previous value, current
 *   value, and elapsed duration
 * @return derived float signal
 */
fun SignalScope<Float>.backwardKernel(
    label: String,
    compute: (previous: Float, current: Float, dt: Duration) -> Float,
): Signal<Float> {
    val source = this
    return SignalScope(series, label, typeOf<Float>()) { index ->
        if (index == 0) {
            DataPoint.Absent
        } else {
            val previous = source[index - 1].valueOrNull() ?: return@SignalScope DataPoint.Absent
            val current = source[index].valueOrNull() ?: return@SignalScope DataPoint.Absent
            val dt = series.frameTimes[index] - series.frameTimes[index - 1]
            DataPoint.Value(compute(previous, current, dt))
        }
    }
}

/**
 * Asserts that both signals share the same underlying [TimeSeries] domain.
 *
 * @param a first signal to compare
 * @param b second signal to compare
 * @return shared [TimeSeries] instance
 * @throws IllegalArgumentException if either signal is not a [SignalScope] or if they belong to
 *   different [TimeSeries] instances
 */
fun <A, B> requireSignalScopeOfSameSeries(a: Signal<A>, b: Signal<B>): TimeSeries {
    contract { returns() implies (a is SignalScope<A> && b is SignalScope<B>) }
    require(a is SignalScope) { "Signal '$a' does not belong to a SignalScope" }
    require(b is SignalScope) { "Signal '$b' does not belong to a SignalScope" }
    require(a.series === b.series) {
        "Signals '$a' and '$b' belong to different TimeSeries (${a.series} vs ${b.series})"
    }
    return a.series
}
