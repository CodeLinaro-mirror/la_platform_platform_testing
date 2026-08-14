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
import com.google.protobuf.ByteString
import kotlin.test.Test
import kotlin.test.assertFailsWith
import platform.test.motion.experimental.proto.Value

class ValuesTest {

    @Test
    fun valueOf_float_createsFloatValueProto() {
        val value = valueOf(42.5f)

        val expected = Value.newBuilder().setFloatValue(42.5f).build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueOf_double_createsDoubleValueProto() {
        val value = valueOf(3.14159)

        val expected = Value.newBuilder().setDoubleValue(3.14159).build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueOf_int_createsIntValueProto() {
        val value = valueOf(123)

        val expected = Value.newBuilder().setIntValue(123L).build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueOf_long_createsIntValueProto() {
        val value = valueOf(9876543210L)

        val expected = Value.newBuilder().setIntValue(9876543210L).build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueOf_boolean_createsBoolValueProto() {
        val value = valueOf(true)

        val expected = Value.newBuilder().setBoolValue(true).build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueOf_string_createsStringValueProto() {
        val value = valueOf("hello")

        val expected = Value.newBuilder().setStringValue("hello").build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueOf_byteArray_createsBytesValueProto() {
        val bytes = byteArrayOf(1, 2, 3)
        val value = valueOf(bytes)

        val expected = Value.newBuilder().setBytesValue(ByteString.copyFrom(bytes)).build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun structOf_createsStructValueProtoWithFields() {
        val value = structOf("x" to valueOf(10f), "y" to valueOf(20f))

        val expected =
            Value.newBuilder()
                .apply {
                    setStruct(
                        Value.Struct.newBuilder().apply {
                            putFields("x", valueOf(10f))
                            putFields("y", valueOf(20f))
                        }
                    )
                }
                .build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueListOf_list_createsListValueProto() {
        val items = listOf(valueOf("a"), valueOf("b"))
        val value = valueListOf(items)

        val expected =
            Value.newBuilder()
                .apply { setList(Value.List.newBuilder().apply { addAllValues(items) }) }
                .build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun valueListOf_vararg_createsListValueProto() {
        val value = valueListOf(valueOf("a"), valueOf("b"))

        val expected =
            Value.newBuilder()
                .apply {
                    setList(
                        Value.List.newBuilder().apply {
                            addValues(valueOf("a"))
                            addValues(valueOf("b"))
                        }
                    )
                }
                .build()
        assertThat(value).isEqualTo(expected)
    }

    @Test
    fun asFloat_fromFloatKind_returnsFloat() {
        val value = valueOf(15.5f)

        assertThat(value.asFloat()).isEqualTo(15.5f)
    }

    @Test
    fun asFloat_fromDoubleKind_throwsTimeSeriesFormatException() {
        val value = valueOf(15.5)

        assertFailsWith<TimeSeriesFormatException> { value.asFloat() }
    }

    @Test
    fun asFloat_fromIntKind_throwsTimeSeriesFormatException() {
        val value = valueOf(100)

        assertFailsWith<TimeSeriesFormatException> { value.asFloat() }
    }

    @Test
    fun asFloat_fromNonFloatKind_throwsTimeSeriesFormatException() {
        val value = valueOf("not a float")

        assertFailsWith<TimeSeriesFormatException> { value.asFloat() }
    }

    @Test
    fun asDouble_fromDoubleKind_returnsDouble() {
        val value = valueOf(3.14)

        assertThat(value.asDouble()).isEqualTo(3.14)
    }

    @Test
    fun asDouble_fromFloatKind_throwsTimeSeriesFormatException() {
        val value = valueOf(2.5f)

        assertFailsWith<TimeSeriesFormatException> { value.asDouble() }
    }

    @Test
    fun asDouble_fromIntKind_throwsTimeSeriesFormatException() {
        val value = valueOf(42)

        assertFailsWith<TimeSeriesFormatException> { value.asDouble() }
    }

    @Test
    fun asDouble_fromNonDoubleKind_throwsTimeSeriesFormatException() {
        val value = valueOf("not a double")

        assertFailsWith<TimeSeriesFormatException> { value.asDouble() }
    }

    @Test
    fun asInt_fromIntKind_returnsInt() {
        val value = valueOf(42)

        assertThat(value.asInt()).isEqualTo(42)
    }

    @Test
    fun asInt_outOfRangeValue_throwsTimeSeriesFormatException() {
        val value = valueOf(Long.MAX_VALUE)

        assertFailsWith<TimeSeriesFormatException> { value.asInt() }
    }

    @Test
    fun asInt_fromNonIntKind_throwsTimeSeriesFormatException() {
        val value = valueOf("not an int")

        assertFailsWith<TimeSeriesFormatException> { value.asInt() }
    }

    @Test
    fun asLong_fromIntKind_returnsLong() {
        val value = valueOf(1234567890123L)

        assertThat(value.asLong()).isEqualTo(1234567890123L)
    }

    @Test
    fun asLong_fromNonIntKind_throwsTimeSeriesFormatException() {
        val value = valueOf("not a long")

        assertFailsWith<TimeSeriesFormatException> { value.asLong() }
    }

    @Test
    fun asBoolean_fromBoolKind_returnsBoolean() {
        val value = valueOf(true)

        assertThat(value.asBoolean()).isTrue()
    }

    @Test
    fun asBoolean_fromNonBoolKind_throwsTimeSeriesFormatException() {
        val value = valueOf("true")

        assertFailsWith<TimeSeriesFormatException> { value.asBoolean() }
    }

    @Test
    fun asString_fromStringKind_returnsString() {
        val value = valueOf("test string")

        assertThat(value.asString()).isEqualTo("test string")
    }

    @Test
    fun asString_fromNonStringKind_throwsTimeSeriesFormatException() {
        val value = valueOf(123)

        assertFailsWith<TimeSeriesFormatException> { value.asString() }
    }

    @Test
    fun asStruct_fromStructKind_returnsFieldsMap() {
        val value = structOf("alpha" to valueOf(1f), "beta" to valueOf(2f))

        val structMap = value.asStruct()
        assertThat(structMap.keys).containsExactly("alpha", "beta")
        assertThat(structMap["alpha"]?.asFloat()).isEqualTo(1f)
        assertThat(structMap["beta"]?.asFloat()).isEqualTo(2f)
    }

    @Test
    fun asStruct_fromNonStructKind_throwsTimeSeriesFormatException() {
        val value = valueOf(123)

        assertFailsWith<TimeSeriesFormatException> { value.asStruct() }
    }

    @Test
    fun asList_fromListKind_returnsValuesList() {
        val items = listOf(valueOf("x"), valueOf("y"))
        val value = valueListOf(items)

        assertThat(value.asList()).containsExactlyElementsIn(items).inOrder()
    }

    @Test
    fun asList_fromNonListKind_throwsTimeSeriesFormatException() {
        val value = valueOf("not a list")

        assertFailsWith<TimeSeriesFormatException> { value.asList() }
    }

    @Test
    fun asByteArray_fromBytesKind_returnsByteArray() {
        val bytes = byteArrayOf(10, 20, 30)
        val value = valueOf(bytes)

        assertThat(value.asByteArray()).isEqualTo(bytes)
    }

    @Test
    fun asByteArray_fromNonBytesKind_throwsTimeSeriesFormatException() {
        val value = valueOf("not bytes")

        assertFailsWith<TimeSeriesFormatException> { value.asByteArray() }
    }

    @Test
    fun field_existingField_returnsFieldValue() {
        val fields = mapOf("width" to valueOf(100f), "height" to valueOf(200f))

        val width = fields.field("width")

        assertThat(width.asFloat()).isEqualTo(100f)
    }

    @Test
    fun field_missingField_throwsTimeSeriesFormatException() {
        val fields = mapOf("width" to valueOf(100f))

        assertFailsWith<TimeSeriesFormatException> { fields.field("height") }
    }
}
