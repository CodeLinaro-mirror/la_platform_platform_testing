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
import kotlin.reflect.KTypeProjection
import kotlin.reflect.full.createType
import platform.test.motion.experimental.proto.Value

/**
 * Wraps [elementCodec] to encode and decode sets [Set]<[E]>.
 *
 * Stores set values as protobuf [Value] messages with [Value.KindCase.LIST] kind.
 */
class SetValueCodec<E>(
    val elementCodec: ValueCodec<E>,
    override val type: KType =
        Set::class.createType(listOf(KTypeProjection.invariant(elementCodec.type))),
) : ValueCodec<Set<E>> {
    override val typeName: String = "${elementCodec.typeName}{}"

    override fun encode(value: Set<E>): Value = valueListOf(value.map { elementCodec.encode(it) })

    override fun decode(stored: Value): Set<E> =
        stored.asList().map { elementCodec.decode(it) }.toSet()
}
