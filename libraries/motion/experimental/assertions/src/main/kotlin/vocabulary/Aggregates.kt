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

import kotlin.collections.map
import platform.test.motion.experimental.assertions.SignalQuery
import platform.test.motion.experimental.assertions.extend.defineQuery
import platform.test.motion.experimental.assertions.extend.value

/**
 * Computes an aggregate value over all present samples in the evaluation window.
 *
 * @param name contextual label describing the aggregate operation
 * @param compute reduction function over present sample values
 * @return computed aggregate value
 */
fun <T> SignalQuery<T>.aggregate(name: String, compute: (List<T>) -> T): T =
    defineQuery(name) {
        val samples = signalView.presentSamples().map { it.value }
        failIf(samples.isEmpty()) {
            "no values present to compute the aggregate in window ${signalView.window}"
        }
        compute(samples)
    }

/**
 * Computes the minimum value among all present samples in the evaluation window.
 *
 * @return minimum sample value
 */
fun SignalQuery<Float>.min(): Float = aggregate("min") { it.min() }

/**
 * Computes the maximum value among all present samples in the evaluation window.
 *
 * @return maximum sample value
 */
fun SignalQuery<Float>.max(): Float = aggregate("max") { it.max() }

/**
 * Computes the arithmetic mean of all present samples in the evaluation window.
 *
 * @return average sample value
 */
fun SignalQuery<Float>.mean(): Float = aggregate("mean") { it.sum() / it.size }
