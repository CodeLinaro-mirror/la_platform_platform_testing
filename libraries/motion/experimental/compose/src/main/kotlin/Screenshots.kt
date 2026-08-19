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

package platform.test.motion.experimental.compose

import androidx.compose.ui.graphics.decodeToImageBitmap
import platform.test.motion.experimental.compose.impl.extensions.captureScreenshot
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.recording.FrameSampleScope

/**
 * Encapsulates a compressed screenshot captured during a motion recording frame.
 *
 * Holds dimensions and raw compressed PNG bytes without retaining uncompressed Android `Bitmap`
 * instances in memory.
 */
interface ScreenCapture {
    /** Width of the captured screenshot in pixels. */
    val width: Int

    /** Height of the captured screenshot in pixels. */
    val height: Int

    /** Compressed PNG image bytes of the captured screenshot. */
    val imageBytes: ByteArray
}

/**
 * Decodes [ScreenCapture.imageBytes] into an [androidx.compose.ui.graphics.ImageBitmap].
 *
 * @return decoded image bitmap
 */
fun ScreenCapture.loadBitmap() = imageBytes.decodeToImageBitmap()

/**
 * Declares a screenshot feature in the sampling plan to capture visual frames on each tick.
 *
 * Screenshots are queued on the UI thread and captured asynchronously off the UI thread to prevent
 * hardware rendering deadlocks. Captured frames are stored under [Screenshots.DebugScreenshot].
 *
 * @param fidelity rendering mode determining whether software canvas or hardware pixel copy is used
 */
fun FrameSampleScope<MotionCaptureRoot>.captureDebugScreenshots(
    fidelity: Screenshots.Fidelity = Screenshots.Fidelity.Software
) = feature(Screenshots.DebugScreenshot) { it.captureScreenshot(fidelity) ?: absent() }

/** Constants and configuration for screenshot capture during motion recording. */
object Screenshots {
    /**
     * How a per-frame screenshot is produced. The trade is speed against RenderThread fidelity; on
     * Robolectric both modes rasterize through the native renderer synchronously, so the
     * distinction only exists on device.
     */
    enum class Fidelity {
        /** Draws the view hierarchy directly into a software [android.graphics.Canvas]. */
        Software,

        /** Captures the rendered frame using hardware [android.view.PixelCopy]. */
        Hardware,
    }

    /** Feature key for storing [ScreenCapture] samples. */
    val DebugScreenshot = FeatureKey<ScreenCapture>("ScreenCapture")
}
