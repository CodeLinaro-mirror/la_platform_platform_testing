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
import kotlin.reflect.KType
import kotlin.reflect.typeOf
import kotlin.test.Test
import kotlin.test.assertFailsWith
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.persistence.codecs.Default

class ValueCodecRegistryTest {

    private val registry = ValueCodecRegistry.Default

    @Test
    fun codecFor_registeredType_returnsCodec() {
        val codec = registry.codecFor<Float>(typeOf<Float>())

        assertThat(codec).isNotNull()
        assertThat(codec?.type).isEqualTo(typeOf<Float>())
    }

    @Test
    fun codecFor_unregisteredType_returnsNull() {
        data class Unregistered(val x: Int)

        val codec = registry.codecFor<Unregistered>(typeOf<Unregistered>())

        assertThat(codec).isNull()
    }

    @Test
    fun codecFor_nullableType_synthesizesNullableCodec() {
        val codec = registry.codecFor<Float?>()

        assertThat(codec).isNotNull()
        assertThat(codec).isInstanceOf(NullableCodec::class.java)
    }

    @Test
    fun codecFor_nullableType_unregisteredBase_returnsNull() {
        data class Unregistered(val x: Int)

        val codec = registry.codecFor<Unregistered?>()

        assertThat(codec).isNull()
    }

    @Test
    fun codecFor_reifiedType_returnsMatchingCodec() {
        val codec = registry.codecFor<Float>()

        assertThat(codec).isNotNull()
        assertThat(codec?.type).isEqualTo(typeOf<Float>())
    }

    @Test
    fun codecForName_registeredName_returnsCodec() {
        val codec = registry.codecForName("float")

        assertThat(codec).isNotNull()
        assertThat(codec?.typeName).isEqualTo("float")
    }

    @Test
    fun codecForName_nullableName_synthesizesNullableCodec() {
        val codec = registry.codecForName("float?")

        assertThat(codec).isNotNull()
        assertThat(codec?.typeName).isEqualTo("float?")
    }

    @Test
    fun codecFor_listType_synthesizesListCodec() {
        val codec = registry.codecFor<List<Float>>()

        assertThat(codec).isNotNull()
        assertThat(codec).isInstanceOf(ListValueCodec::class.java)
        assertThat(codec?.typeName).isEqualTo("float[]")
    }

    @Test
    fun codecFor_nullableListWithNullableElements_synthesizesNestedCodecs() {
        val codec = registry.codecFor<List<String?>?>()

        assertThat(codec).isNotNull()
        assertThat(codec).isInstanceOf(NullableCodec::class.java)
        assertThat(codec?.typeName).isEqualTo("string?[]?")
    }

    @Test
    fun codecForName_listName_synthesizesListCodec() {
        val codec = registry.codecForName("float[]")

        assertThat(codec).isNotNull()
        assertThat(codec?.typeName).isEqualTo("float[]")
        assertThat(codec).isInstanceOf(ListValueCodec::class.java)
    }

    @Test
    fun codecForName_nestedNullableListName_synthesizesNestedCodecs() {
        val codec = registry.codecForName("string?[]?")

        assertThat(codec).isNotNull()
        assertThat(codec?.typeName).isEqualTo("string?[]?")
        assertThat(codec).isInstanceOf(NullableCodec::class.java)
    }

    @Test
    fun codecForName_unregisteredName_returnsNull() {
        val codec = registry.codecForName("nonexistent")

        assertThat(codec).isNull()
    }

    @Test
    fun codecForName_nullableUnregisteredName_returnsNull() {
        val codec = registry.codecForName("nonexistent?")

        assertThat(codec).isNull()
    }

    @Test
    fun requireCodec_registeredType_returnsCodec() {
        val codec = registry.requireCodec<Float>(typeOf<Float>())

        assertThat(codec.typeName).isEqualTo("float")
    }

    @Test
    fun requireCodec_unregisteredType_throwsIllegalArgumentException() {
        data class Unregistered(val x: Int)

        assertFailsWith<IllegalArgumentException> {
            registry.requireCodec<Unregistered>(typeOf<Unregistered>())
        }
    }

    @Test
    fun requireCodec_reifiedRegisteredType_returnsCodec() {
        val codec = registry.requireCodec<Float>()

        assertThat(codec.typeName).isEqualTo("float")
    }

    @Test
    fun requireCodec_reifiedUnregisteredType_throwsIllegalArgumentException() {
        data class Unregistered(val x: Int)

        assertFailsWith<IllegalArgumentException> { registry.requireCodec<Unregistered>() }
    }

    @Test
    fun requireCodecByName_registeredName_returnsCodec() {
        val codec = registry.requireCodecByName("float")

        assertThat(codec.typeName).isEqualTo("float")
    }

    @Test
    fun requireCodecByName_unregisteredName_throwsIllegalArgumentException() {
        assertFailsWith<IllegalArgumentException> { registry.requireCodecByName("unknown") }
    }

    @Test
    fun constructor_withBaseAndAdditionalCodecs_registersAllCodecs() {
        data class CustomPoint(val x: Float, val y: Float)

        val pointCodec =
            object : ValueCodec<CustomPoint> {
                override val type: KType = typeOf<CustomPoint>()
                override val typeName: String = "CustomPoint"

                override fun encode(value: CustomPoint): Value =
                    structOf("x" to valueOf(value.x), "y" to valueOf(value.y))

                override fun decode(stored: Value): CustomPoint {
                    val s = stored.asStruct()
                    return CustomPoint(s.field("x").asFloat(), s.field("y").asFloat())
                }
            }

        val extendedRegistry = ValueCodecRegistry(ValueCodecRegistry.Default, pointCodec)

        assertThat(extendedRegistry.requireCodec<Float>()).isNotNull()
        assertThat(extendedRegistry.requireCodec<CustomPoint>()).isEqualTo(pointCodec)
        assertThat(extendedRegistry.requireCodec<CustomPoint?>()).isNotNull()
    }
}
