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

package platform.test.motion.experimental.timeseries

import com.google.common.truth.Truth.assertThat
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Assert.assertThrows
import org.junit.Test

class TimeSeriesTest {

    private val position = FeatureKey<Float>("position")
    private val visible = FeatureKey<Boolean>("visible")

    private fun sample() =
        series(
            mapOf(position to floats(0f, 1f, 2f, 3f), visible to booleans(true, true, false, false))
        )

    @Test
    fun construction_validatesFrameCount() {
        val e =
            assertThrows(IllegalArgumentException::class.java) {
                TimeSeries(listOf(0.frameTime, 16.frameTime), mapOf(position to floats(1f)))
            }
        assertThat(e).hasMessageThat().contains("position")
    }

    @Test
    fun construction_requiresFrames() {
        assertThrows(IllegalArgumentException::class.java) { TimeSeries(emptyList(), emptyMap()) }
    }

    @Test
    fun construction_requiresStrictlyIncreasingTimes() {
        val e =
            assertThrows(IllegalArgumentException::class.java) {
                TimeSeries(
                    listOf(0.frameTime, 16.frameTime, 16.frameTime),
                    mapOf(position to floats(1f, 2f, 3f)),
                )
            }
        assertThat(e).hasMessageThat().contains("strictly increasing")
    }

    @Test
    fun construction_rejectsDuplicateFeatureNames() {
        val floatPos = FeatureKey<Float>("position")
        val intPos = FeatureKey<Int>("position")
        val e =
            assertThrows(IllegalArgumentException::class.java) {
                TimeSeries(
                    listOf(0.frameTime),
                    mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                        floatPos to floats(1f),
                        intPos to ints(2),
                    ),
                )
            }
        assertThat(e).hasMessageThat().contains("duplicate feature name")
    }

    @Test
    fun frameNavigation() {
        val ts = sample()
        assertThat(ts.frameCount).isEqualTo(4)
        assertThat(ts.start.index).isEqualTo(0)
        assertThat(ts.end.index).isEqualTo(3)
        assertThat(ts.end.time).isEqualTo(48.frameTime)
        assertThat((ts.start + 2).index).isEqualTo(2)
        assertThat((ts.end - 1).index).isEqualTo(2)
        assertThrows(IllegalArgumentException::class.java) { ts.end + 1 }
    }

    @Test
    fun frameAt_exactTimestamp() {
        val ts = sample()
        assertThat(ts.frameAt(32.frameTime).index).isEqualTo(2)
        val e = assertThrows(IllegalArgumentException::class.java) { ts.frameAt(33.frameTime) }
        assertThat(e).hasMessageThat().contains("no frame at 33ms")
    }

    @Test
    fun ranges() {
        val ts = sample()
        val range = ts.frame(1)..ts.frame(3)
        assertThat(range.frameCount).isEqualTo(3)
        assertThat(range.duration).isEqualTo(32.milliseconds)
        assertThat(ts.frame(2) in range).isTrue()
        assertThat(ts.frame(0) in range).isFalse()
        assertThat((ts.frame(1)..ts.frame(2)) in range).isTrue()
        assertThat((ts.frame(0)..ts.frame(2)) in range).isFalse()
        assertThat((ts.frame(1) until ts.frame(3)).endInclusive.index).isEqualTo(2)
    }

    @Test
    fun frames_ofDifferentSeries_rejected() {
        val a = sample()
        val b = sample()
        assertThrows(IllegalArgumentException::class.java) { a.start..b.end }
        assertThrows(IllegalArgumentException::class.java) { a.start < b.end }
    }

    @Test
    fun dataPoints_unknownKey_listsKnownKeys() {
        val other = FeatureKey<Float>("other")
        val e = assertThrows(IllegalArgumentException::class.java) { sample().dataPoints(other) }
        assertThat(e).hasMessageThat().contains("position")
        assertThat(e).hasMessageThat().contains("visible")
    }

    @Test
    fun dataPoints_sameNameDifferentType_rejected() {
        val intPos = FeatureKey<Int>("position")
        val e = assertThrows(IllegalArgumentException::class.java) { sample().dataPoints(intPos) }
        assertThat(e).hasMessageThat().contains("position")
    }

    @Test
    fun dataPoints_sameNameAndTypeDifferentInstance_succeeds() {
        // Value equality: equal (name, type) retrieves recorded data points
        val lookalike = FeatureKey<Float>("position")
        assertThat(sample().dataPoints(lookalike)).isNotEmpty()
    }
}
