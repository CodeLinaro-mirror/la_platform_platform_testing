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
 * Builds a [TimeSeries] test fixture with default 16ms frame intervals starting at 0ms.
 *
 * @param features map of feature keys to their per-frame data points
 * @param frameTimes optional list of frame timestamps; defaults to 16ms increments if omitted
 * @return configured [TimeSeries] instance
 */
fun series(
    features: Map<FeatureKey<*>, List<DataPoint<*>>>,
    frameTimes: List<RecordingTime>? = null,
): TimeSeries {
    require(features.isNotEmpty()) { "features map must not be empty" }
    val frameCount = features.values.first().size
    val frameTimes = frameTimes ?: List(frameCount) { (it * 16).frameTime }
    return TimeSeries(frameTimes, features)
}

/**
 * Wraps the given float [values] into a list of [DataPoint.Value] instances for test fixtures.
 *
 * @param values float numbers to convert
 * @return list of [DataPoint.Value] instances wrapping [values]
 */
fun floats(vararg values: Float): List<DataPoint<Float>> = values.map { DataPoint.Value(it) }

/**
 * Wraps the given boolean [values] into a list of [DataPoint.Value] instances for test fixtures.
 *
 * @param values boolean values to convert
 * @return list of [DataPoint.Value] instances wrapping [values]
 */
fun booleans(vararg values: Boolean): List<DataPoint<Boolean>> = values.map { DataPoint.Value(it) }

/**
 * Wraps the given integer [values] into a list of [DataPoint.Value] instances for test fixtures.
 *
 * @param values int numbers to convert
 * @return list of [DataPoint.Value] instances wrapping [values]
 */
fun ints(vararg values: Int): List<DataPoint<Int>> = values.map { DataPoint.Value(it) }

/**
 * Converts this integer millisecond value into a [RecordingTime].
 *
 * @return [RecordingTime] representation of this millisecond value
 * @receiver elapsed duration in milliseconds
 */
val Int.frameTime
    get() = RecordingTime.fromMilliseconds(this.toLong())
