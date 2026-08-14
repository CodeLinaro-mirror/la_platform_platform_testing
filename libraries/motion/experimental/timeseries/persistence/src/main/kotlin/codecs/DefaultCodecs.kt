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

import kotlin.reflect.KType
import kotlin.reflect.typeOf
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.persistence.ValueCodec
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.asBoolean
import platform.test.motion.experimental.timeseries.persistence.asByteArray
import platform.test.motion.experimental.timeseries.persistence.asDouble
import platform.test.motion.experimental.timeseries.persistence.asFloat
import platform.test.motion.experimental.timeseries.persistence.asInt
import platform.test.motion.experimental.timeseries.persistence.asLong
import platform.test.motion.experimental.timeseries.persistence.asString
import platform.test.motion.experimental.timeseries.persistence.valueOf

/** Default codec registry containing codecs for standard Kotlin primitive and collection types. */
val ValueCodecRegistry.Companion.Default: ValueCodecRegistry by lazy {
    ValueCodecRegistry(
        listOf(
            FloatValueCodec,
            DoubleValueCodec,
            IntValueCodec,
            LongValueCodec,
            ShortValueCodec,
            ByteValueCodec,
            BooleanValueCodec,
            StringValueCodec,
            ByteArrayValueCodec,
        )
    )
}

object FloatValueCodec : ValueCodec<Float> {
    override val type: KType = typeOf<Float>()
    override val typeName: String = "float"

    override fun encode(value: Float): Value = valueOf(value)

    override fun decode(stored: Value): Float = stored.asFloat()
}

object DoubleValueCodec : ValueCodec<Double> {
    override val type: KType = typeOf<Double>()
    override val typeName: String = "double"

    override fun encode(value: Double): Value = valueOf(value)

    override fun decode(stored: Value): Double = stored.asDouble()
}

object IntValueCodec : ValueCodec<Int> {
    override val type: KType = typeOf<Int>()
    override val typeName: String = "int"

    override fun encode(value: Int): Value = valueOf(value)

    override fun decode(stored: Value): Int = stored.asInt()
}

object LongValueCodec : ValueCodec<Long> {
    override val type: KType = typeOf<Long>()
    override val typeName: String = "long"

    override fun encode(value: Long): Value = valueOf(value)

    override fun decode(stored: Value): Long = stored.asLong()
}

object ShortValueCodec : ValueCodec<Short> {
    override val type: KType = typeOf<Short>()
    override val typeName: String = "short"

    override fun encode(value: Short): Value = valueOf(value.toInt())

    override fun decode(stored: Value): Short = stored.asInt().toShort()
}

object ByteValueCodec : ValueCodec<Byte> {
    override val type: KType = typeOf<Byte>()
    override val typeName: String = "byte"

    override fun encode(value: Byte): Value = valueOf(value.toInt())

    override fun decode(stored: Value): Byte = stored.asInt().toByte()
}

object BooleanValueCodec : ValueCodec<Boolean> {
    override val type: KType = typeOf<Boolean>()
    override val typeName: String = "boolean"

    override fun encode(value: Boolean): Value = valueOf(value)

    override fun decode(stored: Value): Boolean = stored.asBoolean()
}

object StringValueCodec : ValueCodec<String> {
    override val type: KType = typeOf<String>()
    override val typeName: String = "string"

    override fun encode(value: String): Value = valueOf(value)

    override fun decode(stored: Value): String = stored.asString()
}

object ByteArrayValueCodec : ValueCodec<ByteArray> {
    override val type: KType = typeOf<ByteArray>()
    override val typeName: String = "bytes"

    override fun encode(value: ByteArray): Value = valueOf(value)

    override fun decode(stored: Value): ByteArray = stored.asByteArray()
}
