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

package platform.test.motion.experimental.assertions.golden

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.rules.TestName
import org.junit.runner.RunWith
import platform.test.motion.experimental.assertions.Truth.assertThat
import platform.test.motion.experimental.assertions.codecs.evaluate
import platform.test.motion.experimental.assertions.codecs.satisfies
import platform.test.motion.experimental.assertions.comparison.FloatTolerance
import platform.test.motion.experimental.assertions.namedEvaluation
import platform.test.motion.experimental.assertions.signal
import platform.test.motion.experimental.assertions.vocabulary.isConstant
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.floats
import platform.test.motion.experimental.timeseries.series
import platform.test.screenshot.GoldenPathManager
import platform.test.screenshot.PathConfig

@RunWith(AndroidJUnit4::class)
class GoldenAssertionTest {

    @get:Rule val testName = TestName()

    private val positionKey = FeatureKey<Float>("position")
    private val alphaKey = FeatureKey<Float>("alpha")

    private lateinit var goldenPathManager: GoldenPathManager

    @BeforeTest
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().context
        goldenPathManager =
            GoldenPathManager(
                appContext = context,
                assetsPathRelativeToBuildRoot =
                    "platform_testing/libraries/motion/experimental/assertions/golden/src/sharedTest/golden",
                pathConfig = PathConfig(),
            )
    }

    @Test
    fun golden_matchingValues_passes() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(10f, 20f, 30f),
                    alphaKey to floats(1f, 1f, 1f),
                )
            )

        val result = timeSeries.evaluate {
            golden(goldenPathManager, "pos_golden") {
                include(signal(positionKey))
                include(signal(alphaKey))
            }
        }

        assertThat(result.passed).isTrue()
        assertThat(result.checks).hasSize(1)
        val check = result.checks[0]
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.PASSED)
        assertThat(check.hasGolden()).isTrue()

        val golden = check.golden
        assertThat(golden.goldenIdentifier).isEqualTo("pos_golden")
        assertThat(golden.actual.series.featuresList).hasSize(2)
        assertThat(golden.actual.series.featuresList.map { it.name })
            .containsExactly("position", "alpha")
        assertThat(golden.hasReference()).isTrue()
        assertThat(golden.reference.series.featuresList).hasSize(2)
    }

    @Test
    fun golden_valueMismatch_recordsFailureWithoutAbortingSubsequentChecks() {
        val actualSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(10f, 25f, 30f),
                    alphaKey to floats(1f, 1f, 1f),
                )
            )

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "pos_mismatch") { include(signal(positionKey)) }
            expect(signal(alphaKey)).isConstant()
        }

        // Golden failed, but subsequent expectation succeeded
        assertThat(result.passed).isFalse()
        assertThat(result.checks).hasSize(2)

        val goldenCheck = result.checks[0]
        assertThat(goldenCheck.verdict).isEqualTo(CheckResult.Verdict.FAILED)
        assertThat(goldenCheck.factsList).hasSize(1)
        assertThat(goldenCheck.factsList[0].frameIndex).isEqualTo(1)
        assertThat(goldenCheck.factsList[0].detail).contains("expected 20.0, was 25.0")
        assertThat(goldenCheck.hasGolden()).isTrue()
        assertThat(goldenCheck.golden.goldenIdentifier).isEqualTo("pos_mismatch")

        val expectCheck = result.checks[1]
        assertThat(expectCheck.verdict).isEqualTo(CheckResult.Verdict.PASSED)
    }

    @Test
    fun golden_missingGolden_recordsMissingReference() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f, 30f)))

        val result = timeSeries.evaluate {
            golden(goldenPathManager, "missing_golden") { include(signal(positionKey)) }
        }

        assertThat(result.passed).isFalse()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.MISSING_REFERENCE)
        assertThat(check.factsList[0].detail).contains("not found")
        assertThat(check.hasGolden()).isTrue()
        assertThat(check.golden.goldenIdentifier).isEqualTo("missing_golden")
        assertThat(check.golden.hasReference()).isFalse()
    }

    @Test
    fun golden_floatToleranceComparison_withinTolerance_passes() {
        val actualSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10.05f, 19.95f)))

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "tolerance_test") {
                include(signal(positionKey), FloatTolerance(0.1f))
            }
        }

        assertThat(result.passed).isTrue()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.PASSED)
        assertThat(check.hasGolden()).isTrue()
    }

    @Test
    fun golden_floatToleranceComparison_exceedingTolerance_failsWithToleranceDescription() {
        val actualSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10.0f, 20.2f)))

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "tolerance_fail_test") {
                include(signal(positionKey), FloatTolerance(0.1f))
            }
        }

        assertThat(result.passed).isFalse()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.FAILED)
        val fact = check.factsList.single()
        assertThat(fact.frameIndex).isEqualTo(1)
        assertThat(fact.detail).contains("expected 20.0 (±0.1), was 20.2")
        assertThat(check.hasGolden()).isTrue()
    }

    @Test
    fun golden_ambientWindow_samplesOnlyNarrowedRange() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(0f, 10f, 20f, 30f, 40f)
                )
            )

        val result = timeSeries.evaluate {
            val subRange = series.fullRange.frames[1]..series.fullRange.frames[3]
            within(subRange, "Middle Window") {
                golden(goldenPathManager, "window_golden") { include(signal(positionKey)) }
            }
        }

        assertThat(result.passed).isTrue()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.PASSED)
        assertThat(check.hasGolden()).isTrue()
        assertThat(check.golden.actual.series.frameTimesMsList).hasSize(3)
        assertThat(check.golden.actual.series.featuresList[0].dataPointsList).hasSize(3)
    }

    @Test
    fun golden_frameCountMismatch_recordsFailure() {
        val actualSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f, 30f, 40f))
            )

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "frame_count_mismatch") { include(signal(positionKey)) }
        }

        assertThat(result.passed).isFalse()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.FAILED)
        val fact = check.factsList.single()
        assertThat(fact.detail).contains("Frame count mismatch: expected 3 frames, but was 4")
        assertThat(check.hasGolden()).isTrue()
    }

    @Test
    fun golden_extraFeatureInGolden_recordsFailure() {
        val actualSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f)))

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "extra_feature") { include(signal(positionKey)) }
        }

        assertThat(result.passed).isFalse()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.FAILED)
        val fact = check.factsList.single()
        assertThat(fact.detail).contains("Golden reference contains extra feature 'alpha'")
        assertThat(check.hasGolden()).isTrue()
    }

    @Test
    fun golden_missingFeatureInGolden_recordsFailure() {
        val actualSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(10f, 20f),
                    alphaKey to floats(1f, 1f),
                )
            )

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "missing_feature") {
                include(signal(positionKey))
                include(signal(alphaKey))
            }
        }

        assertThat(result.passed).isFalse()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.FAILED)
        val fact = check.factsList.single()
        assertThat(fact.detail).contains("Feature 'alpha' is missing in golden reference")
        assertThat(check.hasGolden()).isTrue()
    }

    @Test
    fun golden_presenceMismatch_recordsFailure() {
        val actualSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to listOf(DataPoint.Value(10f), DataPoint.Absent)
                )
            )

        val result = actualSeries.evaluate {
            golden(goldenPathManager, "presence_mismatch") { include(signal(positionKey)) }
        }

        assertThat(result.passed).isFalse()
        val check = result.checks.single()
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.FAILED)
        val fact = check.factsList.single()
        assertThat(fact.frameIndex).isEqualTo(1)
        assertThat(fact.detail).contains("presence mismatch")
        assertThat(check.hasGolden()).isTrue()
    }

    @Test
    fun golden_defaultNameToEvaluationName() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f)))

        val namedId = namedEvaluation("namedEvaluationGolden")

        val result =
            timeSeries.evaluate(namedId) {
                // name is omitted, should default to evaluation name ("namedEvaluationGolden")
                golden(goldenPathManager) { include(signal(positionKey)) }
            }

        assertThat(result.passed).isTrue()
        val check = result.checks.single()
        assertThat(check.hasGolden()).isTrue()
        val golden = check.golden
        assertThat(golden.goldenIdentifier).isEqualTo("namedEvaluationGolden")
        assertThat(check.verdict).isEqualTo(CheckResult.Verdict.PASSED)
    }

    @Test
    fun truthSatisfiesIntegration_failingGolden_throwsAssertionErrorWithUuid() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f)))

        val error =
            assertFailsWith<AssertionError> {
                assertThat(timeSeries).satisfies {
                    golden(goldenPathManager, "missing_golden_ref") { include(signal(positionKey)) }
                }
            }

        assertThat(error.message).contains("Golden file")
        assertThat(error.message).contains("not found")
    }
}
