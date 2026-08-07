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
 * An immutable, multivariate time-series data structure representing values recorded over time.
 *
 * A TimeSeries stores parallel feature columns across a discrete sequence of recorded frames (such
 * as UI animations, state transitions, or simulation steps). Features are identified by referential
 * [FeatureKey] instances, where each feature column contains exactly one [DataPoint] per recorded
 * frame.
 *
 * Frames serve as the primary index, while explicit [frameTimes] are recorded per sample so that
 * physical and temporal calculations (such as velocity, duration, and rate of change) do not assume
 * a fixed frame rate.
 *
 * Invariants enforced during construction:
 * - Must contain at least one frame.
 * - [frameTimes] must be strictly increasing.
 * - Every feature column must contain exactly one [DataPoint] per frame.
 * - Feature key names must be distinct across all registered keys.
 *
 * @property frameTimes strictly increasing list of recording timestamps, one per frame
 * @constructor creates a new time series from [frameTimes] and feature column mappings
 * @throws IllegalArgumentException if [frameTimes] is empty, non-increasing, if column lengths do
 *   not match frame count, or if duplicate feature names are present
 */
class TimeSeries(
    val frameTimes: List<RecordingTime>,
    features: Map<FeatureKey<*>, List<DataPoint<*>>>,
) {
    private val features: Map<FeatureKey<*>, List<DataPoint<*>>> = LinkedHashMap(features)

    /** Total number of frames recorded in this time series. */
    val frameCount: Int
        get() = frameTimes.size

    /** First recorded frame at index 0. */
    val start: Frame
        get() = Frame(this, 0)

    /** Last recorded frame at index `frameCount - 1`. */
    val end: Frame
        get() = Frame(this, frameTimes.lastIndex)

    /** The complete recording window spanning from [start] to [end]. */
    val fullRange: FrameRange
        get() = start..end

    /** The set of all [FeatureKey] column identifiers present in this time series. */
    val keys: Set<FeatureKey<*>>
        get() = features.keys

    /** The 0-based valid frame index range `0 until frameCount`. */
    val frameIndices: IntRange
        get() = frameTimes.indices

    /**
     * Returns the [Frame] pointer at the given 0-based [index].
     *
     * @param index 0-based frame index
     * @return [Frame] representing the sample at [index]
     * @throws IllegalArgumentException if [index] is outside [frameIndices]
     */
    fun frame(index: Int): Frame {
        require(index in frameTimes.indices) {
            "frame index $index out of range ${frameTimes.indices}"
        }
        return Frame(this, index)
    }

    /**
     * Returns the [Frame] recorded at the exact timestamp [time] relative to recording start.
     *
     * @param time exact timestamp to locate
     * @return [Frame] recorded at [time]
     * @throws IllegalArgumentException if no recorded frame matches [time] exactly
     */
    fun frameAt(time: RecordingTime): Frame {
        val index = frameTimes.binarySearch(time)
        require(index >= 0) {
            "no frame at $time recorded frames span ${frameTimes.first()}..${frameTimes.last()}"
        }
        return Frame(this, index)
    }

    /**
     * Returns the recorded [DataPoint] column for the given [key].
     *
     * Key matching uses value equality on (name, type). The returned list is guaranteed to contain
     * exactly [frameCount] entries corresponding 1:1 with [frameIndices].
     *
     * @param T the type of data points recorded for this feature
     * @param key feature key identifier to look up
     * @return ordered list of data points for [key]
     * @throws IllegalArgumentException if [key] is not present in this time series
     */
    fun <T> dataPoints(key: FeatureKey<T>): List<DataPoint<T>> {
        val dataPoints =
            requireNotNull(features[key]) { "unknown feature key [$key]; recorded features: $keys" }
        @Suppress("UNCHECKED_CAST")
        return dataPoints as List<DataPoint<T>>
    }

    override fun toString(): String = "TimeSeries(${frameTimes.size} frames, features=$keys)"

    init {
        require(frameTimes.isNotEmpty()) { "TimeSeries must contain at least one frame" }
        frameTimes.zipWithNext().forEach { (a, b) ->
            require(a < b) { "frame timestamps must be strictly increasing" }
        }
        val names = mutableSetOf<String>()
        features.forEach { (key, dataPoints) ->
            require(names.add(key.name)) { "duplicate feature name [${key.name}]" }
            require(dataPoints.size == frameTimes.size) {
                "feature [${key.name}] has ${dataPoints.size} data points, " +
                    "expected ${frameTimes.size} (one per frame)"
            }
        }
    }
}
