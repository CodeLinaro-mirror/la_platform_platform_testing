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

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import platform.test.motion.experimental.compose.impl.singleNodeOrNull
import platform.test.motion.experimental.timeseries.recording.FrameSampleScope

/**
 * Root context for Compose sampling plans, representing the top-level recording environment.
 *
 * Used as the root receiver in [FrameSampler] to resolve semantics nodes, frame marks, and
 * screenshots.
 */
interface MotionCaptureRoot

/**
 * Scopes feature sampling to the single [SemanticsNode] matching [matcher].
 *
 * Evaluated per frame. If zero nodes or more than one node matches [matcher] on a given frame, the
 * target is considered absent and all features declared within [block] record
 * [platform.test.motion.experimental.timeseries.DataPoint.Absent] for that frame.
 *
 * @param matcher semantics matcher identifying the target node
 * @param useUnmergedTree whether to search the unmerged semantics tree instead of the merged tree
 * @param block configuration block declaring features to extract from the resolved node
 */
fun FrameSampleScope<MotionCaptureRoot>.onNode(
    matcher: SemanticsMatcher,
    useUnmergedTree: Boolean = false,
    block: FrameSampleScope<SemanticsNode>.() -> Unit,
) = on({ context -> context.singleNodeOrNull(matcher, useUnmergedTree) }, block)
