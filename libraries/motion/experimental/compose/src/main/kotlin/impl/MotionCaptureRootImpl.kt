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

package platform.test.motion.experimental.compose.impl

import android.annotation.SuppressLint
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import platform.test.motion.experimental.compose.MotionCaptureRoot
import platform.test.motion.experimental.compose.impl.extensions.FrameMarksExtension
import platform.test.motion.experimental.compose.impl.extensions.PointerInputExtension
import platform.test.motion.experimental.compose.impl.extensions.ScreenshotExtension

/**
 * Internal implementation of [MotionCaptureRoot] providing access to built-in recording extensions.
 *
 * @property motionTestDriver driver for interacting with Compose test semantics and UI thread
 * @property frameMarksExtension extension managing semantic frame marks
 * @property pointerInputExtension extension tracking active pointer positions and touch IDs
 * @property screenshotExtension extension managing deferred per-frame screenshot capture
 */
internal class MotionCaptureRootImpl(
    val motionTestDriver: MotionTestDriver,
    timeSource: RecordingTimeSource,
) : MotionCaptureRoot {
    val frameMarksExtension = FrameMarksExtension()
    val pointerInputExtension = PointerInputExtension(timeSource)
    val screenshotExtension = ScreenshotExtension()
}

/**
 * Finds the single semantics node matching [matcher], or returns `null` if zero or multiple nodes
 * match.
 *
 * @param matcher semantics matcher identifying the target node
 * @param useUnmergedTree whether to search the unmerged semantics tree
 * @return matching semantics node, or `null` if not found or ambiguous
 */
internal fun MotionCaptureRoot.singleNodeOrNull(
    matcher: SemanticsMatcher,
    useUnmergedTree: Boolean,
): SemanticsNode? {
    require(this is MotionCaptureRootImpl)
    return try {
        motionTestDriver.onNode(matcher, useUnmergedTree).fetchSemanticsNode()
    } catch (e: AssertionError) {
        null
    }
}
