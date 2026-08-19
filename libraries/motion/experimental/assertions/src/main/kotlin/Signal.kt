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

package platform.test.motion.experimental.assertions

import kotlin.reflect.KType
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.Frame

/**
 * A time-indexed sequence of sampled values.
 *
 * Signals are derived from [platform.test.motion.experimental.timeseries.TimeSeries] features or
 * from other signals via transformations such as velocity, delta, and mapping.
 */
interface Signal<T> {

    /** Human-readable label identifying this signal to be used in error messages. */
    val label: String

    /** Kotlin [KType] of the sampled values, used to determine value serialization. */
    val type: KType

    /** Returns the sampled [DataPoint] at [frame]. */
    operator fun get(frame: Frame): DataPoint<T>
}
