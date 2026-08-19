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
import kotlin.reflect.typeOf
import kotlin.test.Test
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.persistence.codecs.FloatValueCodec

class NullableCodecTest {

    private val innerCodec = FloatValueCodec
    private val nullableCodec = NullableCodec(innerCodec)

    @Test
    fun type_and_typeName_delegateToInnerCodec() {
        assertThat(nullableCodec.type).isEqualTo(typeOf<Float?>())
        assertThat(nullableCodec.typeName).isEqualTo("float?")
    }

    @Test
    fun encode_nullValue_returnsEmptyValueProto() {
        val encoded = nullableCodec.encode(null)

        assertThat(encoded).isEqualTo(Value.getDefaultInstance())
    }

    @Test
    fun encode_nonNullValue_delegatesToInnerCodec() {
        val encoded = nullableCodec.encode(42.5f)

        val expected = Value.newBuilder().setFloatValue(42.5f).build()
        assertThat(encoded).isEqualTo(expected)
    }

    @Test
    fun decode_emptyValueProto_returnsNull() {
        val unsetValue = Value.getDefaultInstance()

        val decoded = nullableCodec.decode(unsetValue)

        assertThat(decoded).isNull()
    }

    @Test
    fun decode_presentValueProto_returnsDecodedValue() {
        val presentValue = valueOf(15.5f)

        val decoded = nullableCodec.decode(presentValue)

        assertThat(decoded).isEqualTo(15.5f)
    }
}
