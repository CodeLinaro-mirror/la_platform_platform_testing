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

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.experimental.assertions.TimeSeriesSubject.Companion.isGradle
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.codecs.satisfies
import platform.test.motion.experimental.assertions.firstFrame
import platform.test.motion.experimental.assertions.namedEvaluation
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.proto.EvaluationResult as ProtoEvaluationResult
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.RecordingTime
import platform.test.motion.experimental.timeseries.TimeSeries

@RunWith(AndroidJUnit4::class)
class RobolectricEvaluationResultTest {

    @Test
    fun satisfies_inRobolectric_writesEvaluationResultToTmpMotion() {
        assumeTrue(isGradle())
        val key = FeatureKey<Float>("alpha")
        val timeSeries =
            TimeSeries(
                listOf(
                    RecordingTime.fromMilliseconds(0L),
                    RecordingTime.fromMilliseconds(16L),
                    RecordingTime.fromMilliseconds(32L),
                ),
                mapOf(
                    key to listOf(DataPoint.Value(1f), DataPoint.Value(0.5f), DataPoint.Value(0f))
                ),
            )
        val evaluationId = namedEvaluation("robolectric_evaluation_test")

        val targetDir = File("/tmp/motion")
        val artifactFile = File(targetDir, "${evaluationId.uuid}.evaluation.binpb")
        artifactFile.delete()

        assertThat(timeSeries).satisfies(evaluationId) {
            expect(signal(key)).at(firstFrame).isEqualTo(1f)
        }

        try {
            assertThat(artifactFile.exists()).isTrue()
            val parsedResult =
                artifactFile.inputStream().use { ProtoEvaluationResult.parseFrom(it) }
            assertThat(parsedResult.identity.uuid).isEqualTo(evaluationId.uuid)
            assertThat(parsedResult.identity.name).isEqualTo("robolectric_evaluation_test")
            assertThat(parsedResult.checksList).hasSize(1)
            assertThat(parsedResult.checksList[0].verdict).isEqualTo(CheckResult.Verdict.PASSED)
        } finally {
            artifactFile.delete()
        }
    }
}
