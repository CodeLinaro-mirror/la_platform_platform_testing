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

import kotlin.math.abs
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.extend.backwardKernel
import platform.test.motion.experimental.assertions.extend.defineTransform
import platform.test.motion.experimental.assertions.impl.seconds

/**
 * Computes the frame-over-frame difference `v[i] - v[i-1]`.
 *
 * @param label human-readable identifier for the delta signal
 */
fun Signal<Float>.delta(label: String = "delta(${this.label})"): Signal<Float> = defineTransform {
    backwardKernel(label) { previous, current, _ -> current - previous }
}

/**
 * Computes the rate of change in units per second from per-sample timestamps.
 *
 * The first sample evaluates to [platform.test.motion.experimental.timeseries.DataPoint.Absent].
 *
 * @param label human-readable identifier for the velocity signal
 */
fun Signal<Float>.velocity(label: String = "velocity(${this.label})"): Signal<Float> =
    defineTransform {
        backwardKernel(label) { previous, current, dt -> (current - previous) / dt.seconds }
    }

/**
 * Computes the second derivative in units per second squared.
 *
 * The first two samples evaluate to
 * [platform.test.motion.experimental.timeseries.DataPoint.Absent].
 *
 * @param label human-readable identifier for the acceleration signal
 */
fun Signal<Float>.acceleration(label: String = "acceleration(${this.label})"): Signal<Float> =
    velocity("v").velocity(label)

/**
 * Computes the absolute magnitude `|v|` of each sample.
 *
 * @param label human-readable identifier for the magnitude signal
 */
fun Signal<Float>.magnitude(label: String = "magnitude(${this.label})"): Signal<Float> =
    map(label) { abs(it) }

/**
 * Computes the sample-by-sample difference `a[i] - b[i]`.
 *
 * @param label human-readable identifier for the difference signal
 * @throws IllegalArgumentException if [a] and [b] do not belong to the same time series
 */
fun difference(
    a: Signal<Float>,
    b: Signal<Float>,
    label: String = "(${a.label} - ${b.label})",
): Signal<Float> = zip(a, b, label) { x, y -> x - y }
