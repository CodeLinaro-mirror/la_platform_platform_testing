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

import kotlin.reflect.KType
import platform.test.motion.experimental.proto.Value

/**
 * Encodes values of type [T] to and from the protobuf [Value] representation.
 *
 * @param T the type of value being encoded and decoded
 */
interface ValueCodec<T> {
    /** The Kotlin [KType] representing [T]. */
    val type: KType

    /** Human-readable or canonical type name stored in the serialized feature. */
    val typeName: String

    /** Encodes [value] into a protobuf [Value] message. */
    fun encode(value: T): Value

    /**
     * Decodes [stored] protobuf [Value] into the target type [T].
     *
     * @throws TimeSeriesFormatException when [stored] cannot be decoded
     */
    fun decode(stored: Value): T
}

/**
 * Exception thrown when a stored [Value] protobuf cannot be decoded into the expected target type.
 */
class TimeSeriesFormatException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)
