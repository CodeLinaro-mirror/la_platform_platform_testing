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

package platform.test.motion.experimental.timeseries.recording

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.valueOrNull

class TimeSeriesRecorderTest {

    private val alphaKey = FeatureKey<Float>("alpha")
    private val textKey = FeatureKey<String?>("text")
    private val childWidthKey = FeatureKey<Int>("childWidth")

    private class Child(var width: Int)

    private class Root(var alpha: Float, var text: String?, var child: Child?)

    @Test
    fun recordsFramesAndProducesTimeSeries() {
        val root = Root(alpha = 1.0f, text = "initial", child = Child(width = 100))
        val sampler =
            FrameSampler<Root> {
                feature(alphaKey) { it.alpha }
                feature(textKey) { it.text }
                on({ it.child }) { feature(childWidthKey) { it.width } }
            }

        val recorder = createTimeSeriesRecorder(root, sampler)

        recorder.sampleFrame(RecordingTime.fromMilliseconds(0))

        root.alpha = 0.5f
        root.text = null
        root.child = null
        recorder.sampleFrame(RecordingTime.fromMilliseconds(16))

        root.alpha = 0.0f
        root.text = "final"
        root.child = Child(width = 200)
        recorder.sampleFrame(RecordingTime.fromMilliseconds(32))

        val series = recorder.toTimeSeries()

        assertThat(series.frameCount).isEqualTo(3)
        assertThat(series.dataPoints(alphaKey).map { it.valueOrNull() })
            .containsExactly(1.0f, 0.5f, 0.0f)
            .inOrder()

        val textPoints = series.dataPoints(textKey)
        assertThat(textPoints[0]).isEqualTo(DataPoint.Value("initial"))
        assertThat(textPoints[1]).isEqualTo(DataPoint.Value(null))
        assertThat(textPoints[2]).isEqualTo(DataPoint.Value("final"))

        val childWidthPoints = series.dataPoints(childWidthKey)
        assertThat(childWidthPoints[0]).isEqualTo(DataPoint.Value(100))
        assertThat(childWidthPoints[1]).isEqualTo(DataPoint.Absent)
        assertThat(childWidthPoints[2]).isEqualTo(DataPoint.Value(200))
    }

    @Test
    fun absentSignalInFeatureExtractor_producesAbsentDataPoint() {
        val key = FeatureKey<Int>("value")
        var allowSample = true
        val sampler = FrameSampler<Any> { feature(key) { if (allowSample) 42 else absent() } }

        val recorder = createTimeSeriesRecorder(Any(), sampler)
        recorder.sampleFrame(RecordingTime.fromMilliseconds(0))

        allowSample = false
        recorder.sampleFrame(RecordingTime.fromMilliseconds(16))

        val series = recorder.toTimeSeries()
        assertThat(series.dataPoints(key))
            .containsExactly(DataPoint.Value(42), DataPoint.Absent)
            .inOrder()
    }

    @Test
    fun sampleFrame_requiresStrictlyIncreasingTimestamps() {
        val sampler = FrameSampler<Any> { feature(FeatureKey<Int>("test")) { 1 } }
        val recorder = createTimeSeriesRecorder(Any(), sampler)
        recorder.sampleFrame(RecordingTime.fromMilliseconds(16))

        val e1 =
            assertThrows(IllegalArgumentException::class.java) {
                recorder.sampleFrame(RecordingTime.fromMilliseconds(16))
            }
        assertThat(e1).hasMessageThat().contains("strictly increasing")

        val e2 =
            assertThrows(IllegalArgumentException::class.java) {
                recorder.sampleFrame(RecordingTime.fromMilliseconds(0))
            }
        assertThat(e2).hasMessageThat().contains("strictly increasing")
    }

    @Test
    fun toTimeSeries_emptyRecorder_throws() {
        val sampler = FrameSampler<Any> { feature(FeatureKey<Int>("test")) { 1 } }
        val recorder = createTimeSeriesRecorder(Any(), sampler)
        val e = assertThrows(IllegalArgumentException::class.java) { recorder.toTimeSeries() }
        assertThat(e).hasMessageThat().contains("no frames recorded")
    }

    @Test
    fun samplerComposition_combinesDeclarations() {
        val keyA = FeatureKey<Int>("a")
        val keyB = FeatureKey<Int>("b")

        val samplerA = FrameSampler<Any> { feature(keyA) { 1 } }
        val samplerB = FrameSampler<Any> { feature(keyB) { 2 } }
        val combined = samplerA + samplerB

        val recorder = createTimeSeriesRecorder(Any(), combined)
        recorder.sampleFrame(RecordingTime.fromMilliseconds(0))

        val series = recorder.toTimeSeries()
        assertThat(series.keys).containsExactly(keyA, keyB)
    }

    @Test
    fun duplicateKeysOrNames_rejectedDuringPlanCreation() {
        val key = FeatureKey<Int>("duplicate")
        val lookalike = FeatureKey<Int>("duplicate")

        assertThrows(IllegalArgumentException::class.java) {
            createTimeSeriesRecorder(
                Any(),
                FrameSampler {
                    feature(key) { 1 }
                    feature(key) { 2 }
                },
            )
        }

        assertThrows(IllegalArgumentException::class.java) {
            createTimeSeriesRecorder(
                Any(),
                FrameSampler {
                    feature(key) { 1 }
                    feature(lookalike) { 2 }
                },
            )
        }
    }
}
