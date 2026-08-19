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
import kotlin.reflect.full.withNullability
import platform.test.motion.experimental.proto.Value

/**
 * Wraps [inner] to encode and decode nullable values `T?`.
 *
 * Stores `null` as an empty [Value] message with kind unset.
 */
class NullableCodec<T : Any>(
    private val inner: ValueCodec<T>,
    override val type: KType = inner.type.withNullability(true),
) : ValueCodec<T?> {
    override val typeName: String = "${inner.typeName}?"

    override fun encode(value: T?): Value =
        if (value == null) Value.getDefaultInstance() else inner.encode(value)

    override fun decode(stored: Value): T? =
        if (stored.kindCase == Value.KindCase.KIND_NOT_SET) null else inner.decode(stored)
}
