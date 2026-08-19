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

package platform.test.motion.experimental.compose.assertions.codecs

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
import kotlin.reflect.KType
import kotlin.reflect.typeOf
import platform.test.motion.experimental.compose.PointerPosition
import platform.test.motion.experimental.compose.ScreenCapture
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.persistence.ValueCodec
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.asByteArray
import platform.test.motion.experimental.timeseries.persistence.asFloat
import platform.test.motion.experimental.timeseries.persistence.asInt
import platform.test.motion.experimental.timeseries.persistence.asLong
import platform.test.motion.experimental.timeseries.persistence.asStruct
import platform.test.motion.experimental.timeseries.persistence.codecs.Default
import platform.test.motion.experimental.timeseries.persistence.field
import platform.test.motion.experimental.timeseries.persistence.structOf
import platform.test.motion.experimental.timeseries.persistence.valueOf

/**
 * A [ValueCodecRegistry] populated with [ValueCodec] implementations for common Jetpack Compose
 * data types ([Offset], [Size], [Rect], [IntOffset], [IntSize], [IntRect], [Dp], [DpOffset],
 * [DpSize], [DpRect], [Color], [PointerPosition]).
 */
val ValueCodecRegistry.Companion.Compose: ValueCodecRegistry
    get() = ComposeValueCodecRegistry

private val ComposeValueCodecRegistry: ValueCodecRegistry =
    ValueCodecRegistry(
        ValueCodecRegistry.Default,
        OffsetValueCodec,
        SizeValueCodec,
        RectValueCodec,
        IntOffsetValueCodec,
        IntSizeValueCodec,
        IntRectValueCodec,
        DpValueCodec,
        DpOffsetValueCodec,
        DpSizeValueCodec,
        DpRectValueCodec,
        ColorValueCodec,
        PointerPositionValueCodec,
        ScreenCaptureCodec,
    )

/**
 * Codec for encoding and decoding [Offset] values into protobuf [Value] structures with `x` and `y`
 * float fields.
 */
object OffsetValueCodec : ValueCodec<Offset> {
    override val type: KType = typeOf<Offset>()
    override val typeName: String = "Offset"

    override fun encode(value: Offset): Value =
        Value.newBuilder().setOffset(Value.Offset.newBuilder().setX(value.x).setY(value.y)).build()

    override fun decode(stored: Value): Offset {
        val o = stored.offset
        return Offset(o.x, o.y)
    }
}

/**
 * Codec for encoding and decoding [Size] values into protobuf [Value] structures with `width` and
 * `height` float fields.
 */
object SizeValueCodec : ValueCodec<Size> {
    override val type: KType = typeOf<Size>()
    override val typeName: String = "Size"

    override fun encode(value: Size): Value =
        Value.newBuilder()
            .setSize(Value.Size.newBuilder().setWidth(value.width).setHeight(value.height))
            .build()

    override fun decode(stored: Value): Size {
        val s = stored.size
        return Size(s.width, s.height)
    }
}

/**
 * Codec for encoding and decoding [Rect] values into protobuf [Value] structures with `left`,
 * `top`, `right`, and `bottom` float fields.
 */
object RectValueCodec : ValueCodec<Rect> {
    override val type: KType = typeOf<Rect>()
    override val typeName: String = "Rect"

    override fun encode(value: Rect): Value =
        Value.newBuilder()
            .setRect(
                Value.Rect.newBuilder()
                    .setLeft(value.left)
                    .setTop(value.top)
                    .setRight(value.right)
                    .setBottom(value.bottom)
            )
            .build()

    override fun decode(stored: Value): Rect {
        val r = stored.rect
        return Rect(left = r.left, top = r.top, right = r.right, bottom = r.bottom)
    }
}

/**
 * Codec for encoding and decoding [IntOffset] values into protobuf [Value] structures with `x` and
 * `y` integer fields.
 */
object IntOffsetValueCodec : ValueCodec<IntOffset> {
    override val type: KType = typeOf<IntOffset>()
    override val typeName: String = "IntOffset"

    override fun encode(value: IntOffset): Value =
        structOf("x" to valueOf(value.x), "y" to valueOf(value.y))

    override fun decode(stored: Value): IntOffset {
        val s = stored.asStruct()
        return IntOffset(s.field("x").asInt(), s.field("y").asInt())
    }
}

/**
 * Codec for encoding and decoding [IntSize] values into protobuf [Value] structures with `width`
 * and `height` integer fields.
 */
object IntSizeValueCodec : ValueCodec<IntSize> {
    override val type: KType = typeOf<IntSize>()
    override val typeName: String = "IntSize"

    override fun encode(value: IntSize): Value =
        structOf("width" to valueOf(value.width), "height" to valueOf(value.height))

    override fun decode(stored: Value): IntSize {
        val s = stored.asStruct()
        return IntSize(s.field("width").asInt(), s.field("height").asInt())
    }
}

/**
 * Codec for encoding and decoding [IntRect] values into protobuf [Value] structures with `left`,
 * `top`, `right`, and `bottom` integer fields.
 */
object IntRectValueCodec : ValueCodec<IntRect> {
    override val type: KType = typeOf<IntRect>()
    override val typeName: String = "IntRect"

    override fun encode(value: IntRect): Value =
        structOf(
            "left" to valueOf(value.left),
            "top" to valueOf(value.top),
            "right" to valueOf(value.right),
            "bottom" to valueOf(value.bottom),
        )

    override fun decode(stored: Value): IntRect {
        val s = stored.asStruct()
        return IntRect(
            left = s.field("left").asInt(),
            top = s.field("top").asInt(),
            right = s.field("right").asInt(),
            bottom = s.field("bottom").asInt(),
        )
    }
}

/** Codec for encoding and decoding [Dp] values into scalar float protobuf [Value] messages. */
object DpValueCodec : ValueCodec<Dp> {
    override val type: KType = typeOf<Dp>()
    override val typeName: String = "Dp"

    override fun encode(value: Dp): Value = valueOf(value.value)

    override fun decode(stored: Value): Dp = Dp(stored.asFloat())
}

/**
 * Codec for encoding and decoding [DpOffset] values into protobuf [Value] structures with `x` and
 * `y` float fields in dp units.
 */
object DpOffsetValueCodec : ValueCodec<DpOffset> {
    override val type: KType = typeOf<DpOffset>()
    override val typeName: String = "DpOffset"

    override fun encode(value: DpOffset): Value =
        structOf("x" to valueOf(value.x.value), "y" to valueOf(value.y.value))

    override fun decode(stored: Value): DpOffset {
        val s = stored.asStruct()
        return DpOffset(s.field("x").asFloat().dp, s.field("y").asFloat().dp)
    }
}

/**
 * Codec for encoding and decoding [DpSize] values into protobuf [Value] structures with `width` and
 * `height` float fields in dp units.
 */
object DpSizeValueCodec : ValueCodec<DpSize> {
    override val type: KType = typeOf<DpSize>()
    override val typeName: String = "DpSize"

    override fun encode(value: DpSize): Value =
        structOf("width" to valueOf(value.width.value), "height" to valueOf(value.height.value))

    override fun decode(stored: Value): DpSize {
        val s = stored.asStruct()
        return DpSize(s.field("width").asFloat().dp, s.field("height").asFloat().dp)
    }
}

/**
 * Codec for encoding and decoding [DpRect] values into protobuf [Value] structures with `left`,
 * `top`, `right`, and `bottom` float fields in dp units.
 */
object DpRectValueCodec : ValueCodec<DpRect> {
    override val type: KType = typeOf<DpRect>()
    override val typeName: String = "DpRect"

    override fun encode(value: DpRect): Value =
        structOf(
            "left" to valueOf(value.left.value),
            "top" to valueOf(value.top.value),
            "right" to valueOf(value.right.value),
            "bottom" to valueOf(value.bottom.value),
        )

    override fun decode(stored: Value): DpRect {
        val s = stored.asStruct()
        return DpRect(
            left = s.field("left").asFloat().dp,
            top = s.field("top").asFloat().dp,
            right = s.field("right").asFloat().dp,
            bottom = s.field("bottom").asFloat().dp,
        )
    }
}

/**
 * Codec for encoding and decoding Compose [Color] values into 64-bit integer protobuf [Value]
 * messages.
 */
object ColorValueCodec : ValueCodec<Color> {
    override val type: KType = typeOf<Color>()
    override val typeName: String = "Color"

    override fun encode(value: Color): Value =
        Value.newBuilder()
            .setColor(
                Value.Color.newBuilder()
                    .setRed(value.red)
                    .setGreen(value.green)
                    .setBlue(value.blue)
                    .setAlpha(value.alpha)
            )
            .build()

    override fun decode(stored: Value): Color {
        val c = stored.color
        return Color(red = c.red, green = c.green, blue = c.blue, alpha = c.alpha)
    }
}

/**
 * Codec for encoding and decoding [PointerPosition] values into protobuf [Value] structures with
 * `pointerId`, `touchId`, `position`, and `time` fields.
 */
object PointerPositionValueCodec : ValueCodec<PointerPosition> {
    override val type: KType = typeOf<PointerPosition>()
    override val typeName: String = "PointerPosition"

    override fun encode(value: PointerPosition): Value =
        structOf(
            "pointerId" to valueOf(value.pointerId),
            "touchId" to valueOf(value.touchId),
            "position" to OffsetValueCodec.encode(value.position),
            "time" to valueOf(value.time.milliseconds),
        )

    override fun decode(stored: Value): PointerPosition {
        val s = stored.asStruct()
        return PointerPosition(
            pointerId = s.field("pointerId").asInt(),
            touchId = s.field("touchId").asInt(),
            position = OffsetValueCodec.decode(s.field("position")),
            time = RecordingTime.fromMilliseconds(s.field("time").asLong()),
        )
    }
}

/**
 * Codec for encoding and decoding sets of [ScreenCapture] values into protobuf [Value] messages.
 */
object ScreenCaptureCodec : ValueCodec<ScreenCapture> {
    override val type: KType = typeOf<ScreenCapture>()
    override val typeName: String = "ScreenCapture"

    override fun encode(value: ScreenCapture): Value =
        structOf(
            "width" to valueOf(value.width),
            "height" to valueOf(value.height),
            "imageBytes" to valueOf(value.imageBytes),
        )

    override fun decode(stored: Value): ScreenCapture =
        with(stored.asStruct()) {
            ScreenCaptureImpl(
                width = field("width").asInt(),
                height = field("height").asInt(),
                imageBytes = field("imageBytes").asByteArray(),
            )
        }

    private class ScreenCaptureImpl(
        override val width: Int,
        override val height: Int,
        override val imageBytes: ByteArray,
    ) : ScreenCapture
}
