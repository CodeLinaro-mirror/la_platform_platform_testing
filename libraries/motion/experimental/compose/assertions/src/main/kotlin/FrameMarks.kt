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

import platform.test.motion.experimental.assertions.EvaluationScope
import platform.test.motion.experimental.assertions.extend.defineQuery
import platform.test.motion.experimental.assertions.extend.value
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.compose.FrameMarks
import platform.test.motion.experimental.timeseries.Frame

/**
 * Queries for the first [Frame] where a mark matching [name] was recorded.
 *
 * @param name mark string identifier to look for
 * @return the first recorded frame containing [name] in its marks set
 */
fun EvaluationScope.firstMarkedFrame(name: String): Frame =
    on(signal(FrameMarks.Key)).defineQuery("marked $name") {
        failIfNull(signalView.presentSamples().firstOrNull { it.value.contains(name) }?.frame) {
            "no frame marked '$name' found"
        }
    }

/**
 * Queries for all recorded [Frame] instances where a mark matching [name] was recorded.
 *
 * @param name mark string identifier to filter for
 * @return ordered list of frames where [name] was recorded
 */
fun EvaluationScope.markedFrames(name: String): List<Frame> =
    on(signal(FrameMarks.Key)).defineQuery("marked '$name'") {
        signalView.presentSamples().filter { it.value.contains(name) }.map { it.frame }.toList()
    }
