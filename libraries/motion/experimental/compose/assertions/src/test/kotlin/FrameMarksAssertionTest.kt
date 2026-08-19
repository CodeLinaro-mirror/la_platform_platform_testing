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

import com.google.common.truth.Truth.assertThat
import kotlin.test.Test
import platform.test.motion.experimental.compose.FrameMarks
import platform.test.motion.experimental.compose.assertions.codecs.evaluate
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.TimeSeries

class FrameMarksAssertionTest {

    private val frameTimes =
        listOf(
            RecordingTime.fromMilliseconds(0),
            RecordingTime.fromMilliseconds(16),
            RecordingTime.fromMilliseconds(32),
        )

    @Test
    fun firstMarkedFrame_resolvesMatchingFrame() {
        val series =
            TimeSeries(
                frameTimes,
                mapOf(
                    FrameMarks.Key to
                        listOf(
                            DataPoint.Value(listOf("start")),
                            DataPoint.Value(listOf("step1")),
                            DataPoint.Value(listOf("step1", "end")),
                        )
                ),
            )

        var resolvedStart: Int? = null
        var resolvedStep1: Int? = null
        val result = series.evaluate {
            resolvedStart = firstMarkedFrame("start").index
            resolvedStep1 = firstMarkedFrame("step1").index
        }

        assertThat(result.passed).isTrue()
        assertThat(resolvedStart).isEqualTo(0)
        assertThat(resolvedStep1).isEqualTo(1)
    }

    @Test
    fun firstMarkedFrame_nonExistentMark_recordsCheckFailure() {
        val series =
            TimeSeries(
                frameTimes,
                mapOf(
                    FrameMarks.Key to
                        listOf(
                            DataPoint.Value(listOf("start")),
                            DataPoint.Value(emptyList()),
                            DataPoint.Value(emptyList()),
                        )
                ),
            )

        val result = series.evaluate { firstMarkedFrame("does_not_exist") }

        assertThat(result.passed).isFalse()
        assertThat(result.checks).hasSize(1)
        assertThat(result.checks.first().factsList.first().detail)
            .contains("no frame marked 'does_not_exist' found")
    }

    @Test
    fun markedFrames_returnsAllOccurrences() {
        val series =
            TimeSeries(
                frameTimes,
                mapOf(
                    FrameMarks.Key to
                        listOf(
                            DataPoint.Value(listOf("loop")),
                            DataPoint.Value(emptyList()),
                            DataPoint.Value(listOf("loop")),
                        )
                ),
            )

        var frames: List<Int>? = null
        val result = series.evaluate { frames = markedFrames("loop").map { it.index } }

        assertThat(result.passed).isTrue()
        assertThat(frames).containsExactly(0, 2).inOrder()
    }
}
