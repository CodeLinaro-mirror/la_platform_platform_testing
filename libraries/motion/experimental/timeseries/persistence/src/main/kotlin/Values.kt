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

import com.google.protobuf.ByteString
import platform.test.motion.experimental.proto.Value

/** Constructs a protobuf [Value] message wrapping a [Float]. */
fun valueOf(value: Float): Value = Value.newBuilder().setFloatValue(value).build()

/** Constructs a protobuf [Value] message wrapping a [Double]. */
fun valueOf(value: Double): Value = Value.newBuilder().setDoubleValue(value).build()

/** Constructs a protobuf [Value] message wrapping an [Int]. */
fun valueOf(value: Int): Value = Value.newBuilder().setIntValue(value.toLong()).build()

/** Constructs a protobuf [Value] message wrapping a [Long]. */
fun valueOf(value: Long): Value = Value.newBuilder().setIntValue(value).build()

/** Constructs a protobuf [Value] message wrapping a [Boolean]. */
fun valueOf(value: Boolean): Value = Value.newBuilder().setBoolValue(value).build()

/** Constructs a protobuf [Value] message wrapping a [String]. */
fun valueOf(value: String): Value = Value.newBuilder().setStringValue(value).build()

/** Constructs a protobuf [Value] message wrapping a [ByteArray]. */
fun valueOf(bytes: ByteArray): Value =
    Value.newBuilder().setBytesValue(ByteString.copyFrom(bytes)).build()

/** A composite value as named fields — how a user-defined type is stored. */
fun structOf(vararg fields: Pair<String, Value>): Value =
    Value.newBuilder()
        .apply {
            setStruct(
                Value.Struct.newBuilder().apply {
                    fields.forEach { putFields(it.first, it.second) }
                }
            )
        }
        .build()

/** Constructs a list protobuf [Value] message wrapping [values]. */
fun valueListOf(values: List<Value>): Value =
    Value.newBuilder()
        .apply { setList(Value.List.newBuilder().apply { addAllValues(values) }) }
        .build()

/** Constructs a list protobuf [Value] message wrapping [values]. */
fun valueListOf(vararg values: Value): Value = valueListOf(values.toList())

/** Extracts a [Float] from this [Value]. */
fun Value.asFloat(): Float =
    if (kindCase == Value.KindCase.FLOAT_VALUE) floatValue
    else throw TimeSeriesFormatException("expected a float, got [$kindCase]")

/** Extracts a [Double] from this [Value]. */
fun Value.asDouble(): Double =
    if (kindCase == Value.KindCase.DOUBLE_VALUE) doubleValue
    else throw TimeSeriesFormatException("expected a double, got [$kindCase]")

/** Extracts an [Int] from this [Value]. */
fun Value.asInt(): Int =
    if (kindCase == Value.KindCase.INT_VALUE) intValue.toIntOrThrow()
    else throw TimeSeriesFormatException("expected an int, got [$kindCase]")

/** Extracts a [Long] from this [Value]. */
fun Value.asLong(): Long =
    if (kindCase == Value.KindCase.INT_VALUE) intValue
    else throw TimeSeriesFormatException("expected a long, got [$kindCase]")

/** Extracts a [Boolean] from this [Value]. */
fun Value.asBoolean(): Boolean =
    if (kindCase == Value.KindCase.BOOL_VALUE) boolValue
    else throw TimeSeriesFormatException("expected a boolean, got [$kindCase]")

/** Extracts a [String] from this [Value]. */
fun Value.asString(): String =
    if (kindCase == Value.KindCase.STRING_VALUE) stringValue
    else throw TimeSeriesFormatException("expected a string, got [$kindCase]")

/** Extracts a map of fields from this struct [Value]. */
fun Value.asStruct(): Map<String, Value> =
    if (kindCase == Value.KindCase.STRUCT) struct.fieldsMap
    else throw TimeSeriesFormatException("expected a struct, got [$kindCase]")

/** Extracts a list of [Value] messages from this list [Value]. */
fun Value.asList(): List<Value> =
    if (kindCase == Value.KindCase.LIST) list.valuesList
    else throw TimeSeriesFormatException("expected a list, got [$kindCase]")

/** Extracts a [ByteArray] from this bytes [Value]. */
fun Value.asByteArray(): ByteArray =
    if (kindCase == Value.KindCase.BYTES_VALUE) bytesValue.toByteArray()
    else throw TimeSeriesFormatException("expected bytes, got [$kindCase]")

/** The named field, or throws [TimeSeriesFormatException] when the struct does not carry it. */
fun Map<String, Value>.field(name: String): Value =
    this[name] ?: throw TimeSeriesFormatException("struct has no field [$name]")

internal fun Long.toIntOrThrow(): Int =
    if (this in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) toInt()
    else throw TimeSeriesFormatException("int value [$this] is out of range")
