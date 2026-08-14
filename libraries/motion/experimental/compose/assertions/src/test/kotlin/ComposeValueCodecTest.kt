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

package platform.test.motion.experimental.compose.assertions

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import kotlin.test.Test
import platform.test.motion.experimental.compose.PointerPosition
import platform.test.motion.experimental.compose.assertions.codecs.Compose
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.codecFor
import platform.test.motion.experimental.timeseries.persistence.requireCodec

class ComposeValueCodecTest {

    private val registry = ValueCodecRegistry.Compose

    @Test
    fun offsetCodec_roundtrip() {
        val codec = registry.requireCodec<Offset>()
        val value = Offset(12.5f, 48.0f)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun sizeCodec_roundtrip() {
        val codec = registry.requireCodec<Size>()
        val value = Size(100f, 200f)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun rectCodec_roundtrip() {
        val codec = registry.requireCodec<Rect>()
        val value = Rect(0f, 10f, 100f, 200f)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun intOffsetCodec_roundtrip() {
        val codec = registry.requireCodec<IntOffset>()
        val value = IntOffset(15, -30)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun intSizeCodec_roundtrip() {
        val codec = registry.requireCodec<IntSize>()
        val value = IntSize(640, 480)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun intRectCodec_roundtrip() {
        val codec = registry.requireCodec<IntRect>()
        val value = IntRect(10, 20, 300, 400)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun dpCodec_roundtrip() {
        val codec = registry.requireCodec<Dp>()
        val value = 42.5.dp
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun dpOffsetCodec_roundtrip() {
        val codec = registry.requireCodec<DpOffset>()
        val value = DpOffset(16.dp, 32.dp)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun dpSizeCodec_roundtrip() {
        val codec = registry.requireCodec<DpSize>()
        val value = DpSize(120.dp, 80.dp)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun dpRectCodec_roundtrip() {
        val codec = registry.requireCodec<DpRect>()
        val value = DpRect(4.dp, 8.dp, 100.dp, 200.dp)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun colorCodec_roundtrip() {
        val codec = registry.requireCodec<Color>()
        val value = Color(0xFF123456)
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun pointerPositionCodec_roundtrip() {
        val codec = registry.requireCodec<PointerPosition>()
        val value =
            PointerPosition(
                pointerId = 1,
                touchId = 42,
                position = Offset(100f, 200f),
                time = RecordingTime.fromMilliseconds(16L),
            )
        val encoded = codec.encode(value)
        val decoded = codec.decode(encoded)
        assertThat(decoded).isEqualTo(value)
    }

    @Test
    fun pointerPositionListCodec_roundtrip() {
        val codec = registry.requireCodec<List<PointerPosition>>()
        val p1 =
            PointerPosition(
                pointerId = 1,
                touchId = 42,
                position = Offset(100f, 200f),
                time = RecordingTime.fromMilliseconds(16L),
            )
        val p2 =
            PointerPosition(
                pointerId = 2,
                touchId = 43,
                position = Offset(300f, 400f),
                time = RecordingTime.fromMilliseconds(32L),
            )
        val list = listOf(p1, p2)
        val encoded = codec.encode(list)
        val decoded = codec.decode(encoded)
        assertThat(decoded).containsExactlyElementsIn(list).inOrder()
    }

    @Test
    fun pointerPositionSetCodec_roundtrip() {
        val codec = registry.requireCodec<Set<PointerPosition>>()
        val p1 =
            PointerPosition(
                pointerId = 1,
                touchId = 42,
                position = Offset(100f, 200f),
                time = RecordingTime.fromMilliseconds(16L),
            )
        val p2 =
            PointerPosition(
                pointerId = 2,
                touchId = 43,
                position = Offset(300f, 400f),
                time = RecordingTime.fromMilliseconds(32L),
            )
        val set = setOf(p1, p2)
        val encoded = codec.encode(set)
        val decoded = codec.decode(encoded)
        assertThat(decoded).containsExactlyElementsIn(set)
    }

    @Test
    fun nullableComposeCodec_synthesizedCorrectly() {
        val codec = registry.codecFor<Offset?>()
        assertThat(codec).isNotNull()
        val nullEncoded = codec!!.encode(null)
        assertThat(codec.decode(nullEncoded)).isNull()

        val value = Offset(10f, 20f)
        val nonNullEncoded = codec.encode(value)
        assertThat(codec.decode(nonNullEncoded)).isEqualTo(value)
    }
}
