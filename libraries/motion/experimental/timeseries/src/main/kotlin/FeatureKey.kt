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

import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Identity of a feature column in a [TimeSeries].
 *
 * Value equality is based on [name] and [type]: two key instances with identical names and types
 * refer to the same feature column.
 *
 * In addition to type equality, the [name] must be unique within any single [TimeSeries]: two
 * distinct key instances with identical names are rejected during recording and construction.
 *
 * @param T the type of the sampled feature values associated with this key
 * @property name serialized name for failure messages, golden files, and debugging
 * @property type Kotlin [KType] of the feature, used to determine value serialization
 * @constructor creates a new feature key with the given [name] and [type]
 */
data class FeatureKey<T>(val name: String, val type: KType) {
    override fun toString(): String = name
}

/**
 * Creates a [FeatureKey] for type [T], capturing the reified [KType] for serialization.
 *
 * @param T the reified feature value type
 * @param name unique identifier string for the feature
 * @return a new [FeatureKey] instance capturing [T]
 */
inline fun <reified T> FeatureKey(name: String): FeatureKey<T> = FeatureKey(name, typeOf<T>())
