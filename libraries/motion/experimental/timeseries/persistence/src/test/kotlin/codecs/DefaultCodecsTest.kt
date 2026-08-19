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

package platform.test.motion.experimental.timeseries.persistence.codecs

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.extensions.proto.LiteProtoTruth.assertThat
import kotlin.test.Test
import kotlin.test.assertFailsWith
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.persistence.TimeSeriesFormatException
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.requireCodec
import platform.test.motion.experimental.timeseries.persistence.valueOf

class DefaultCodecsTest {

    @Test
    fun floatValueCodec_encodeAndDecode_preservesValue() {
        val encoded = FloatValueCodec.encode(42.5f)
        val expected = Value.newBuilder().setFloatValue(42.5f).build()
        assertThat(encoded).isEqualTo(expected)

        val decoded = FloatValueCodec.decode(encoded)
        assertThat(decoded).isEqualTo(42.5f)
    }

    @Test
    fun floatValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf("not a float")

        assertFailsWith<TimeSeriesFormatException> { FloatValueCodec.decode(invalidValue) }
    }

    @Test
    fun doubleValueCodec_encodeAndDecode_preservesValue() {
        val encoded = DoubleValueCodec.encode(3.14159)
        val expected = Value.newBuilder().setDoubleValue(3.14159).build()
        assertThat(encoded).isEqualTo(expected)

        val decoded = DoubleValueCodec.decode(encoded)
        assertThat(decoded).isEqualTo(3.14159)
    }

    @Test
    fun doubleValueCodec_decode_fromFloatOrInt_throwsTimeSeriesFormatException() {
        val floatVal = valueOf(2.5f)
        val intVal = valueOf(42)

        assertFailsWith<TimeSeriesFormatException> { DoubleValueCodec.decode(floatVal) }
        assertFailsWith<TimeSeriesFormatException> { DoubleValueCodec.decode(intVal) }
    }

    @Test
    fun doubleValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf("not a double")

        assertFailsWith<TimeSeriesFormatException> { DoubleValueCodec.decode(invalidValue) }
    }

    @Test
    fun intValueCodec_encodeAndDecode_preservesValue() {
        val encoded = IntValueCodec.encode(123)
        val expected = Value.newBuilder().setIntValue(123L).build()
        assertThat(encoded).isEqualTo(expected)

        val decoded = IntValueCodec.decode(encoded)
        assertThat(decoded).isEqualTo(123)
    }

    @Test
    fun intValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf("not an int")

        assertFailsWith<TimeSeriesFormatException> { IntValueCodec.decode(invalidValue) }
    }

    @Test
    fun longValueCodec_encodeAndDecode_preservesValue() {
        val encoded = LongValueCodec.encode(9876543210L)
        val expected = Value.newBuilder().setIntValue(9876543210L).build()
        assertThat(encoded).isEqualTo(expected)

        val decoded = LongValueCodec.decode(encoded)
        assertThat(decoded).isEqualTo(9876543210L)
    }

    @Test
    fun longValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf("not a long")

        assertFailsWith<TimeSeriesFormatException> { LongValueCodec.decode(invalidValue) }
    }

    @Test
    fun booleanValueCodec_encodeAndDecode_preservesValue() {
        val encoded = BooleanValueCodec.encode(true)
        val expected = Value.newBuilder().setBoolValue(true).build()
        assertThat(encoded).isEqualTo(expected)

        val decoded = BooleanValueCodec.decode(encoded)
        assertThat(decoded).isTrue()
    }

    @Test
    fun booleanValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf("not a boolean")

        assertFailsWith<TimeSeriesFormatException> { BooleanValueCodec.decode(invalidValue) }
    }

    @Test
    fun stringValueCodec_encodeAndDecode_preservesValue() {
        val encoded = StringValueCodec.encode("hello world")
        val expected = Value.newBuilder().setStringValue("hello world").build()
        assertThat(encoded).isEqualTo(expected)

        val decoded = StringValueCodec.decode(encoded)
        assertThat(decoded).isEqualTo("hello world")
    }

    @Test
    fun stringValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf(123)

        assertFailsWith<TimeSeriesFormatException> { StringValueCodec.decode(invalidValue) }
    }

    @Test
    fun byteArrayValueCodec_encodeAndDecode_preservesValue() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val encoded = ByteArrayValueCodec.encode(bytes)
        val decoded = ByteArrayValueCodec.decode(encoded)

        assertThat(decoded).isEqualTo(bytes)
    }

    @Test
    fun byteArrayValueCodec_decode_typeMismatch_throwsTimeSeriesFormatException() {
        val invalidValue = valueOf("not bytes")

        assertFailsWith<TimeSeriesFormatException> { ByteArrayValueCodec.decode(invalidValue) }
    }

    @Test
    fun listCodec_encodeAndDecode_preservesValue() {
        val codec = ValueCodecRegistry.Default.requireCodec<List<String>>()
        assertThat(codec.typeName).isEqualTo("string[]")

        val list = listOf("alpha", "beta", "gamma")
        val encoded = codec.encode(list)
        val decoded = codec.decode(encoded)

        assertThat(decoded).containsExactly("alpha", "beta", "gamma").inOrder()
    }

    @Test
    fun setCodec_encodeAndDecode_preservesValue() {
        val codec = ValueCodecRegistry.Default.requireCodec<Set<String>>()
        assertThat(codec.typeName).isEqualTo("string{}")

        val set = setOf("alpha", "beta", "gamma")
        val encoded = codec.encode(set)
        val decoded = codec.decode(encoded)

        assertThat(decoded).containsExactly("alpha", "beta", "gamma")
    }
}
