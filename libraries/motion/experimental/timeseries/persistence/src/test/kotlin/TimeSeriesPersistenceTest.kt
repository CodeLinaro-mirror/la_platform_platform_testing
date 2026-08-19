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

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.extensions.proto.LiteProtoTruth.assertThat
import kotlin.test.Test
import platform.test.motion.experimental.proto.DataPoint as ProtoDataPoint
import platform.test.motion.experimental.proto.Feature as ProtoFeature
import platform.test.motion.experimental.proto.TimeSeries as ProtoTimeSeries
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.persistence.codecs.Default
import platform.test.motion.experimental.timeseries.persistence.codecs.FloatValueCodec
import platform.test.motion.experimental.timeseries.series

class TimeSeriesPersistenceTest {

    private val positionKey = FeatureKey<Float>("position")
    private val nullableNameKey = FeatureKey<String?>("name")

    @Test
    fun dataPoint_toProto_absentPoint_leavesValueUnset() {
        val absentPoint = DataPoint.Absent

        val proto = absentPoint.toProto(FloatValueCodec)

        assertThat(proto).isEqualTo(ProtoDataPoint.getDefaultInstance())
    }

    @Test
    fun dataPoint_toProto_valuePoint_encodesValue() {
        val valuePoint = DataPoint.Value(42.5f)

        val proto = valuePoint.toProto(FloatValueCodec)

        val expected = ProtoDataPoint.newBuilder().setValue(valueOf(42.5f)).build()
        assertThat(proto).isEqualTo(expected)
    }

    @Test
    fun protoDataPoint_toDataPoint_withoutValue_returnsAbsent() {
        val proto = ProtoDataPoint.getDefaultInstance()

        val dataPoint = proto.toDataPoint(FloatValueCodec)

        assertThat(dataPoint).isEqualTo(DataPoint.Absent)
    }

    @Test
    fun protoDataPoint_toDataPoint_withValue_returnsValue() {
        val proto = ProtoDataPoint.newBuilder().setValue(valueOf(42.5f)).build()

        val dataPoint = proto.toDataPoint(FloatValueCodec)

        assertThat(dataPoint).isEqualTo(DataPoint.Value(42.5f))
    }

    @Test
    fun encodeFeature_createsProtoFeatureWithNameTypeAndDataPoints() {
        val dataPoints = listOf(DataPoint.Value(1f), DataPoint.Absent, DataPoint.Value(3f))

        val feature = encodeFeature("position", dataPoints, FloatValueCodec)

        val expected =
            ProtoFeature.newBuilder()
                .apply {
                    name = "position"
                    type = "float"
                    addDataPoints(ProtoDataPoint.newBuilder().setValue(valueOf(1f)))
                    addDataPoints(ProtoDataPoint.getDefaultInstance())
                    addDataPoints(ProtoDataPoint.newBuilder().setValue(valueOf(3f)))
                }
                .build()
        assertThat(feature).isEqualTo(expected)
    }

    @Test
    fun toProto_serializesFrameTimesAndFeatures() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to
                        listOf(DataPoint.Value(10f), DataPoint.Absent, DataPoint.Value(30f)),
                    nullableNameKey to
                        listOf(DataPoint.Value("alpha"), DataPoint.Value(null), DataPoint.Absent),
                )
            )

        val proto = timeSeries.toProto(ValueCodecRegistry.Default)

        val expected =
            ProtoTimeSeries.newBuilder()
                .apply {
                    addAllFrameTimesMs(listOf(0L, 16L, 32L))
                    addFeatures(
                        ProtoFeature.newBuilder().apply {
                            name = "position"
                            type = "float"
                            addDataPoints(ProtoDataPoint.newBuilder().setValue(valueOf(10f)))
                            addDataPoints(ProtoDataPoint.getDefaultInstance())
                            addDataPoints(ProtoDataPoint.newBuilder().setValue(valueOf(30f)))
                        }
                    )
                    addFeatures(
                        ProtoFeature.newBuilder().apply {
                            name = "name"
                            type = "string?"
                            addDataPoints(ProtoDataPoint.newBuilder().setValue(valueOf("alpha")))
                            addDataPoints(
                                ProtoDataPoint.newBuilder().setValue(Value.getDefaultInstance())
                            )
                            addDataPoints(ProtoDataPoint.getDefaultInstance())
                        }
                    )
                }
                .build()
        assertThat(proto).isEqualTo(expected)
    }

    @Test
    fun toTimeSeries_deserializesFrameTimesAndFeatures() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to
                        listOf(DataPoint.Value(10f), DataPoint.Absent, DataPoint.Value(30f)),
                    nullableNameKey to
                        listOf(DataPoint.Value("alpha"), DataPoint.Value(null), DataPoint.Absent),
                )
            )
        val proto = timeSeries.toProto(ValueCodecRegistry.Default)

        val restored = proto.toTimeSeries(ValueCodecRegistry.Default)

        assertThat(restored.frameCount).isEqualTo(3)
        assertThat(restored.frameTimes)
            .containsExactly(
                RecordingTime.fromMilliseconds(0L),
                RecordingTime.fromMilliseconds(16L),
                RecordingTime.fromMilliseconds(32L),
            )
            .inOrder()
        assertThat(restored.keys.map { it.name }).containsExactly("position", "name")
    }

    @Test
    fun timeSeries_roundtrip_preservesPresentAndAbsentDataPoints() {
        val originalSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to
                        listOf(DataPoint.Value(10f), DataPoint.Absent, DataPoint.Value(30f)),
                    nullableNameKey to
                        listOf(DataPoint.Value("alpha"), DataPoint.Value(null), DataPoint.Absent),
                )
            )

        val proto = originalSeries.toProto(ValueCodecRegistry.Default)
        val restored = proto.toTimeSeries(ValueCodecRegistry.Default)

        val posKey = restored.keys.first { it.name == "position" }
        val posPoints = restored.dataPoints(posKey)
        assertThat(posPoints)
            .containsExactly(DataPoint.Value(10f), DataPoint.Absent, DataPoint.Value(30f))
            .inOrder()

        val nameKey = restored.keys.first { it.name == "name" }
        val namePoints = restored.dataPoints(nameKey)
        assertThat(namePoints)
            .containsExactly(DataPoint.Value("alpha"), DataPoint.Value(null), DataPoint.Absent)
            .inOrder()
    }
}
