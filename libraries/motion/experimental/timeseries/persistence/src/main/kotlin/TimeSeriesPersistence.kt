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

package platform.test.motion.experimental.timeseries.persistence

import platform.test.motion.experimental.proto.DataPoint as ProtoDataPoint
import platform.test.motion.experimental.proto.Feature as ProtoFeature
import platform.test.motion.experimental.proto.TimeSeries as ProtoTimeSeries
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.isPresent

/**
 * Converts this [TimeSeries] to a protobuf [ProtoTimeSeries] message using [registry].
 *
 * @param registry codec registry for converting feature values to [Value] protos
 * @return serialized protobuf time series
 */
fun TimeSeries.toProto(registry: ValueCodecRegistry): ProtoTimeSeries {

    fun <T> encodeFeature(key: FeatureKey<T>, registry: ValueCodecRegistry): ProtoFeature =
        encodeFeature(key.name, dataPoints(key), registry.requireCodec<T>(key.type))

    return ProtoTimeSeries.newBuilder()
        .apply {
            addAllFrameTimesMs(frameTimes.map { it.milliseconds })
            keys.forEach { key -> addFeatures(encodeFeature(key, registry)) }
        }
        .build()
}

/**
 * Decodes a protobuf [ProtoTimeSeries] into a [TimeSeries] using [registry].
 *
 * @param registry codec registry for decoding feature values from [Value] protos
 * @return deserialized time series
 */
fun ProtoTimeSeries.toTimeSeries(registry: ValueCodecRegistry): TimeSeries {
    val frameTimes = frameTimesMsList.map { RecordingTime.fromMilliseconds(it) }
    val featureMap = mutableMapOf<FeatureKey<*>, List<DataPoint<*>>>()

    featuresList.forEach { protoFeature ->
        val codec = registry.requireCodecByName(protoFeature.type)
        val key = FeatureKey<Any?>(protoFeature.name, codec.type)
        val dataPoints = protoFeature.dataPointsList.map { it.toDataPoint(codec) }
        featureMap[key] = dataPoints
    }

    return TimeSeries(frameTimes, featureMap)
}

/**
 * Converts a [DataPoint] to its protobuf [ProtoDataPoint] representation.
 *
 * @param codec value codec to encode the payload if present
 * @return serialized protobuf data point
 */
fun <T> DataPoint<T>.toProto(codec: ValueCodec<T>): ProtoDataPoint {
    return ProtoDataPoint.newBuilder()
        .apply {
            if (isPresent()) {
                value = codec.encode(this@toProto.value)
            }
            // Absent data points leave Value unset in proto
        }
        .build()
}

/**
 * Decodes a protobuf [ProtoDataPoint] into a [DataPoint] using [codec].
 *
 * @param codec value codec to decode the payload if present
 * @return decoded data point
 */
fun <T> ProtoDataPoint.toDataPoint(codec: ValueCodec<T>): DataPoint<T> {
    return if (!hasValue()) {
        DataPoint.Absent
    } else {
        DataPoint.Value(codec.decode(value))
    }
}

/**
 * Decodes a star-projected protobuf [ProtoDataPoint] into a [DataPoint] using [codec].
 *
 * @param codec value codec to decode the payload if present
 * @return decoded data point
 */
@JvmName("toDataPointAny")
fun ProtoDataPoint.toDataPoint(codec: ValueCodec<*>): DataPoint<Any?> {
    return if (!hasValue()) {
        DataPoint.Absent
    } else {
        DataPoint.Value(codec.decode(value))
    }
}

/**
 * Encodes a feature column with [name] and [dataPoints] using [codec] into a [ProtoFeature].
 *
 * @param name feature column name
 * @param dataPoints sampled data points
 * @param codec value codec for encoding value payloads
 * @return serialized protobuf feature
 */
fun <T> encodeFeature(
    name: String,
    dataPoints: List<DataPoint<T>>,
    codec: ValueCodec<T>,
): ProtoFeature {
    return ProtoFeature.newBuilder()
        .apply {
            this.name = name
            this.type = codec.typeName
            dataPoints.forEach { dataPoint -> addDataPoints(dataPoint.toProto(codec)) }
        }
        .build()
}
