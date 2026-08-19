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

@file:OptIn(ExperimentalTestApi::class)

package platform.test.motion.experimental.compose

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.experimental.compose.sugar.runComposeMotionTest
import platform.test.motion.experimental.timeseries.DataPoint

@RunWith(AndroidJUnit4::class)
class FrameMarksTest {

    @Test
    fun markFrame_noMarks_alwaysIncludesFrameMarks() = runComposeMotionTest {
        setContent {}

        val ts = record(sampling = {}) {}

        val markPoints = ts.dataPoints(FrameMarks.Key)
        assertThat(markPoints).hasSize(1)
        assertThat(markPoints[0]).isEqualTo(DataPoint.Value(emptyList<String>()))
    }

    @Test
    fun markFrame_markFirstFrame_isAppliedToFirstFrame() = runComposeMotionTest {
        setContent {}

        val ts = record(sampling = {}) { markFrame("mark") }

        val markPoints = ts.dataPoints(FrameMarks.Key)
        assertThat(markPoints).hasSize(1)
        assertThat(markPoints[0]).isEqualTo(DataPoint.Value(listOf("mark")))
    }

    @Test
    fun markFrame_markWithoutNextFrame_isIgnored() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                awaitNextFrame()
                markFrame("ignored")
            }

        val markPoints = ts.dataPoints(FrameMarks.Key)
        assertThat(markPoints).hasSize(1)
        assertThat(markPoints[0]).isEqualTo(DataPoint.Value(emptyList<String>()))
    }

    @Test
    fun markFrame_attachesToUpcomingFrameSample() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                markFrame("start")
                awaitNextFrame()
                markFrame("step1")
                awaitFrames(2)
                markFrame("finish")
                awaitNextFrame()
            }

        assertThat(ts.frameCount).isEqualTo(4)

        val markPoints = ts.dataPoints(FrameMarks.Key)
        assertThat(markPoints).hasSize(4)
        assertThat(markPoints[0]).isEqualTo(DataPoint.Value(listOf("start")))
        assertThat(markPoints[1]).isEqualTo(DataPoint.Value(listOf("step1")))
        assertThat(markPoints[2]).isEqualTo(DataPoint.Value(emptyList<String>()))
        assertThat(markPoints[3]).isEqualTo(DataPoint.Value(listOf("finish")))
    }

    @Test
    fun markFrame_multipleMarksOnSameFrame_aggregatesIntoSet() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                markFrame("alpha")
                markFrame("beta")
                markFrame("gamma")
                awaitNextFrame()
                markFrame("delta")
                awaitNextFrame()
            }

        assertThat(ts.frameCount).isEqualTo(2)

        val markPoints = ts.dataPoints(FrameMarks.Key)
        assertThat(markPoints[0]).isEqualTo(DataPoint.Value(listOf("alpha", "beta", "gamma")))
        assertThat(markPoints[1]).isEqualTo(DataPoint.Value(listOf("delta")))
    }

    @Test
    fun markFrame_sameMarkOnMultipleFrames_returnsAllOccurrences() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                markFrame("checkpoint")
                awaitFrames(2)
                markFrame("checkpoint")
                awaitFrames(2)
                markFrame("checkpoint")
                awaitNextFrame()
            }

        assertThat(ts.frameCount).isEqualTo(5)

        val markPoints = ts.dataPoints(FrameMarks.Key)
        assertThat(markPoints)
            .containsExactly(
                DataPoint.Value(listOf("checkpoint")),
                DataPoint.Value(emptyList<String>()),
                DataPoint.Value(listOf("checkpoint")),
                DataPoint.Value(emptyList<String>()),
                DataPoint.Value(listOf("checkpoint")),
            )
            .inOrder()
    }

    @Test
    fun firstMarkedFrame_nonExistentMark_returnsNull() = runComposeMotionTest {
        setContent {}

        val ts =
            record(sampling = {}) {
                markFrame("exists")
                awaitFrames(2)
            }

        assertThat(ts.firstMarkedFrame("does_not_exist")).isNull()
        assertThat(ts.markedFrames("does_not_exist")).isEmpty()
    }
}
