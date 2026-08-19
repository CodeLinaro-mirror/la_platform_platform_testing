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

@file:SuppressLint("VisibleForTests")

package platform.test.motion.experimental.compose.impl.extensions

import android.annotation.RequiresApi
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.HandlerExecutor
import android.view.PixelCopy
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import androidx.core.graphics.createBitmap
import androidx.test.platform.graphics.HardwareRendererCompat
import java.io.ByteArrayOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import platform.test.motion.experimental.compose.MotionCaptureRoot
import platform.test.motion.experimental.compose.ScreenCapture
import platform.test.motion.experimental.compose.Screenshots.Fidelity
import platform.test.motion.experimental.compose.impl.Environment
import platform.test.motion.experimental.compose.impl.MotionCaptureRootImpl
import platform.test.motion.experimental.compose.impl.UiThreadInvoker
import platform.test.motion.experimental.compose.impl.singleNodeOrNull

/**
 * Extension coordinating deferred screenshot capture across recording frames.
 *
 * Queues screenshot requests during frame sampling on the UI thread and captures them off the UI
 * thread to prevent hardware rendering deadlocks.
 */
internal class ScreenshotExtension {

    private val pendingScreenshots = mutableListOf<DeferredScreenCapture>()

    /** Enqueues a screenshot to be captured after the UI thread frame block exits. */
    fun enqueueScreenCapture(screenCapture: DeferredScreenCapture) {
        pendingScreenshots.add(screenCapture)
    }

    /** Triggers screenshot capture for all enqueued frames. */
    fun capturePendingScreenshots() {
        pendingScreenshots.forEach { it.captureScreen() }
        pendingScreenshots.clear()
    }
}

/**
 * Enqueues a screenshot capture for the current frame of the root view.
 *
 * @param fidelity rendering mode (software canvas or hardware pixel copy)
 * @return deferred [ScreenCapture] handle, or `null` if the root view could not be resolved
 */
internal fun MotionCaptureRoot.captureScreenshot(fidelity: Fidelity): ScreenCapture? {
    require(this is MotionCaptureRootImpl)

    val rootNode = singleNodeOrNull(isRoot(), useUnmergedTree = false) ?: return null
    val rootView = (rootNode.root as? ViewRootForTest)?.view ?: return null

    val screenCapture =
        when (fidelity) {
            Fidelity.Software -> SoftwareScreenCapture(rootView, motionTestDriver.invokeOnUiThread)
            Fidelity.Hardware ->
                if (Environment.isRobolectric) {
                    RobolectricScreenCapture(rootView, motionTestDriver.invokeOnUiThread)
                } else {
                    HardwareScreenCapture(rootView, motionTestDriver.invokeOnUiThread)
                }
        }

    screenshotExtension.enqueueScreenCapture(screenCapture)
    return screenCapture
}

/**
 * Concrete [ScreenCapture] holding captured dimensions and compressed image bytes.
 *
 * @property width width of the screenshot in pixels
 * @property height height of the screenshot in pixels
 * @property imageBytes compressed PNG image bytes
 */
internal class ScreenCaptureImpl(
    override val width: Int,
    override val height: Int,
    override val imageBytes: ByteArray,
) : ScreenCapture

/** Base class for screenshots captured lazily after the UI thread frame block exits. */
internal abstract class DeferredScreenCapture : ScreenCapture {

    /** Executes the rasterization and compresses the captured bitmap into PNG bytes. */
    fun captureScreen() {
        require(captured == null) { "Screenshot already captured" }
        captured =
            captureBitmap().let { bitmap ->
                try {
                    val imageBytes =
                        ByteArrayOutputStream().use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            out.toByteArray()
                        }

                    ScreenCaptureImpl(bitmap.width, bitmap.height, imageBytes)
                } finally {
                    bitmap.recycle()
                }
            }
    }

    /** Rasterizes the view into an Android [Bitmap]. */
    protected abstract fun captureBitmap(): Bitmap

    private var captured: ScreenCapture? = null

    private fun requireCapture(): ScreenCapture = requireNotNull(captured)

    override val width: Int
        get() = requireCapture().width

    override val height: Int
        get() = requireCapture().height

    override val imageBytes: ByteArray
        get() = requireCapture().imageBytes
}

/**
 * Screenshot capture using software [Canvas] rasterization on the UI thread.
 *
 * @param view root view to draw
 * @param uiThreadInvoker invoker for executing drawing commands on the UI thread
 */
internal class SoftwareScreenCapture(
    private val view: View,
    private val uiThreadInvoker: UiThreadInvoker,
) : DeferredScreenCapture() {
    override fun captureBitmap(): Bitmap {
        return createBitmap(view.width, view.height).also { bitmap ->
            uiThreadInvoker { view.draw(Canvas(bitmap)) }
        }
    }
}

/**
 * Screenshot capture using hardware [PixelCopy] on API 34+.
 *
 * @param view root view to capture
 */
internal class HardwareScreenCapture(
    private val view: View,
    private val uiThreadInvoker: UiThreadInvoker,
) : DeferredScreenCapture() {
    override fun captureBitmap(): Bitmap {

        val wasDrawingEnabled = HardwareRendererCompat.isDrawingEnabled()
        if (!wasDrawingEnabled) HardwareRendererCompat.setDrawingEnabled(true)

        try {
            val committed = CountDownLatch(1)
            uiThreadInvoker {
                view.viewTreeObserver.registerFrameCommitCallback { committed.countDown() }
                view.invalidate()
            }

            check(committed.await(2, TimeUnit.SECONDS)) { "No frame was committed within 2s" }
            return view.generateBitmapFromPixelCopy()
        } finally {
            if (!wasDrawingEnabled) HardwareRendererCompat.setDrawingEnabled(false)
        }
    }
}

/**
 * Screenshot capture for Robolectric environments using synchronous pixel copying.
 *
 * @param view root view to capture
 */
internal class RobolectricScreenCapture(
    private val view: View,
    private val uiThreadInvoker: UiThreadInvoker,
) : DeferredScreenCapture() {
    override fun captureBitmap(): Bitmap {
        uiThreadInvoker { view.invalidate() }
        return view.generateBitmapFromPixelCopy()
    }
}

// Screen capture is derived from androidx/test/core/view/ViewCapture.kt. Intentionally NOT using
// the AndroidX version (or the platform_testing ViewCapture clone), since they all synchronize too
// extensively to the compose state / to the main thread, which is already under tight control in
// the motion test loop. The performance gains are substantial for the frame-by-frame recording,
// hence warranting the own implementation. Only supports new API though.
@RequiresApi(34)
private fun View.generateBitmapFromPixelCopy(): Bitmap {
    val future = CompletableFuture<Bitmap>()

    val locationInWindow = intArrayOf(0, 0)
    getLocationInWindow(locationInWindow)
    val x = locationInWindow[0]
    val y = locationInWindow[1]
    val sourceRect = Rect(x, y, x + this.width, y + this.height)

    val request =
        PixelCopy.Request.Builder.ofWindow(this)
            .setSourceRect(sourceRect)
            .setDestinationBitmap(createBitmap(width, height))
            .build()
    PixelCopy.request(request, HandlerExecutor(handler)) { result ->
        if (result.status == PixelCopy.SUCCESS) {
            future.complete(result.bitmap)
        } else {
            future.completeExceptionally(RuntimeException("PixelCopy failed: ${result.status}"))
        }
    }

    try {
        return future.get(2, TimeUnit.SECONDS)
    } catch (e: ExecutionException) {
        throw e.cause ?: e
    }
}
