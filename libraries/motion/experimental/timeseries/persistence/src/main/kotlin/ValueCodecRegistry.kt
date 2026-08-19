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
import kotlin.reflect.typeOf

/** Registry mapping [KType] types to their corresponding [ValueCodec]. */
class ValueCodecRegistry(val codecs: List<ValueCodec<*>>) {

    @Suppress("UNCHECKED_CAST")
    fun <T> codecFor(type: KType): ValueCodec<T>? {
        val exact = codecs.firstOrNull { it.type == type }
        if (exact != null) return exact as ValueCodec<T>

        if (type.classifier == List::class) {
            val elementType = type.arguments.singleOrNull()?.type ?: return null
            val elementCodec = codecFor<Any?>(elementType) ?: return null
            val listCodec = ListValueCodec(elementCodec, type)
            return if (type.isMarkedNullable) {
                NullableCodec(listCodec as ValueCodec<Any>, type) as ValueCodec<T>
            } else {
                listCodec as ValueCodec<T>
            }
        }

        if (type.classifier == Set::class) {
            val elementType = type.arguments.singleOrNull()?.type ?: return null
            val elementCodec = codecFor<Any?>(elementType) ?: return null
            val setCodec = SetValueCodec(elementCodec, type)
            return if (type.isMarkedNullable) {
                NullableCodec(setCodec as ValueCodec<Any>, type) as ValueCodec<T>
            } else {
                setCodec as ValueCodec<T>
            }
        }

        if (type.isMarkedNullable) {
            val nonNullable =
                codecs.firstOrNull {
                    it.type.classifier == type.classifier && !it.type.isMarkedNullable
                } ?: return null
            return NullableCodec(nonNullable as ValueCodec<Any>, type) as ValueCodec<T>
        }
        return null
    }

    fun codecForName(typeName: String): ValueCodec<*>? {
        val exact = codecs.firstOrNull { it.typeName == typeName }
        if (exact != null) return exact

        if (typeName.endsWith("?")) {
            val baseName = typeName.removeSuffix("?")
            val nonNullable = codecForName(baseName) ?: return null
            return NullableCodec(nonNullable as ValueCodec<Any>)
        }

        if (typeName.endsWith("[]")) {
            val elementTypeName = typeName.removeSuffix("[]")
            val elementCodec = codecForName(elementTypeName) ?: return null
            return ListValueCodec(elementCodec)
        }

        if (typeName.endsWith("{}")) {
            val elementTypeName = typeName.removeSuffix("{}")
            val elementCodec = codecForName(elementTypeName) ?: return null
            return SetValueCodec(elementCodec)
        }
        return null
    }

    fun <T> requireCodec(type: KType): ValueCodec<T> =
        codecFor(type) ?: throw IllegalArgumentException("No ValueCodec registered for type: $type")

    fun requireCodecByName(typeName: String): ValueCodec<*> =
        codecForName(typeName)
            ?: throw IllegalArgumentException("No ValueCodec registered for typeName: $typeName")

    companion object
}

inline fun <reified T> ValueCodecRegistry.codecFor(): ValueCodec<T>? = codecFor(typeOf<T>())

inline fun <reified T> ValueCodecRegistry.requireCodec(): ValueCodec<T> = requireCodec(typeOf<T>())

fun ValueCodecRegistry(
    base: ValueCodecRegistry,
    vararg additionalCodecs: ValueCodec<*>,
): ValueCodecRegistry = ValueCodecRegistry(base.codecs + additionalCodecs.toList())
