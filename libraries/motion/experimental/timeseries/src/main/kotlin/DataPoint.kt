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

package platform.test.motion.experimental.timeseries

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

/**
 * A sampled value of type [T], or [Absent] if the sample could not be taken.
 *
 * Explicitly supports nullable [T] values: a successfully sampled `null` is stored as [Value],
 * whereas [Absent] indicates that the subject could not be sampled.
 *
 * @param T the type of the sampled value
 */
sealed interface DataPoint<out T> {
    /**
     * A sampled value.
     *
     * @param T the type of the sampled value
     * @property value the recorded value, which may be `null` if [T] is a nullable type
     * @constructor creates a data point holding [value]
     */
    data class Value<T>(val value: T) : DataPoint<T> {
        override fun toString(): String = value.toString()
    }

    /** Sentinel indicating that the subject could not be sampled. */
    object Absent : DataPoint<Nothing> {
        override fun toString(): String = "{{absent}}"
    }
}

/**
 * Returns `true` if this data point contains a sampled [DataPoint.Value].
 *
 * @param T the type of the feature value
 * @return `true` if this data point is a [DataPoint.Value], or `false` if it is [DataPoint.Absent]
 */
fun <T> DataPoint<T>.isPresent(): Boolean {
    contract { returns(true) implies (this@isPresent is DataPoint.Value<T>) }
    return this is DataPoint.Value<T>
}

/**
 * Returns `true` if this data point is [DataPoint.Absent].
 *
 * @param T the type of the feature value
 * @return `true` if this data point is [DataPoint.Absent], or `false` if it is a [DataPoint.Value]
 */
fun <T> DataPoint<T>.isAbsent(): Boolean {
    contract { returns(true) implies (this@isAbsent is DataPoint.Absent) }
    return this is DataPoint.Absent
}

/**
 * Returns the underlying value if this data point is a [DataPoint.Value], or `null` if it is
 * [DataPoint.Absent].
 *
 * This function is intentionally restricted to non-nullable types [T] (`T : Any`) so that `null`
 * unambiguously denotes an [DataPoint.Absent] data point rather than a recorded `null` payload.
 *
 * @param T the non-nullable type of the feature value
 * @return the recorded value, or `null` if this data point is [DataPoint.Absent]
 */
fun <T : Any> DataPoint<T>.valueOrNull(): T? = (this as? DataPoint.Value<T>)?.value

/**
 * Returns the recorded [DataPoint.Value.value], throwing an [IllegalArgumentException] if absent.
 *
 * @param T the type of the feature value
 * @return the recorded value wrapped in this data point
 * @throws IllegalArgumentException if this data point is [DataPoint.Absent]
 */
fun <T> DataPoint<T>.requireValue(): T {
    contract { returns() implies (this@requireValue is DataPoint.Value<T>) }
    require(this is DataPoint.Value)
    return value
}
