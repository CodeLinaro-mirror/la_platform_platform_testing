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

package platform.test.motion.experimental.assertions

import com.google.common.truth.Truth.assertThat
import kotlin.reflect.KType
import kotlin.reflect.typeOf
import kotlin.test.Test
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.rules.TestName
import platform.test.motion.experimental.assertions.codecs.evaluate
import platform.test.motion.experimental.assertions.comparison.FloatTolerance
import platform.test.motion.experimental.assertions.vocabulary.always
import platform.test.motion.experimental.assertions.vocabulary.first
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysAtLeast
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysAtMost
import platform.test.motion.experimental.assertions.vocabulary.isAlwaysEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isConstant
import platform.test.motion.experimental.assertions.vocabulary.isEqualTo
import platform.test.motion.experimental.assertions.vocabulary.isMonotonicallyDecreasing
import platform.test.motion.experimental.assertions.vocabulary.isMonotonicallyIncreasing
import platform.test.motion.experimental.assertions.vocabulary.last
import platform.test.motion.experimental.assertions.vocabulary.map
import platform.test.motion.experimental.assertions.vocabulary.max
import platform.test.motion.experimental.assertions.vocabulary.mean
import platform.test.motion.experimental.assertions.vocabulary.min
import platform.test.motion.experimental.assertions.vocabulary.velocity
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.proto.Value
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.floats
import platform.test.motion.experimental.timeseries.persistence.ValueCodec
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.asFloat
import platform.test.motion.experimental.timeseries.persistence.asStruct
import platform.test.motion.experimental.timeseries.persistence.codecs.Default
import platform.test.motion.experimental.timeseries.persistence.field
import platform.test.motion.experimental.timeseries.persistence.structOf
import platform.test.motion.experimental.timeseries.persistence.valueOf
import platform.test.motion.experimental.timeseries.series

class AssertionsTest {

    @get:Rule val testName = TestName()

    private val positionKey = FeatureKey<Float>("position")
    private val alphaKey = FeatureKey<Float>("alpha")

    @Test
    fun always_passing_recordsPass() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(1f, 2f, 3f, 4f)))

        val result = timeSeries.evaluate { expect(signal(positionKey)).always { it > 0f } }

        assertThat(result.passed).isTrue()
        assertThat(result.checks).hasSize(1)
        assertThat(result.checks[0].verdict).isEqualTo(CheckResult.Verdict.PASSED)
    }

    @Test
    fun always_collectsAllFailingFramesWithoutAborting() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(1f, -2f, 3f, -4f, -5f)
                )
            )

        val result = timeSeries.evaluate { expect(signal(positionKey)).always { it > 0f } }

        assertThat(result.passed).isFalse()
        val failure = result.checks.single { it.verdict == CheckResult.Verdict.FAILED }
        assertThat(failure.factsList).hasSize(3)
        assertThat(failure.factsList.map { it.frameIndex }).containsExactly(1, 3, 4).inOrder()
    }

    @Test
    fun wherePresent_skipsAbsentFrames() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to
                        listOf(
                            DataPoint.Value(1f),
                            DataPoint.Absent,
                            DataPoint.Value(3f),
                            DataPoint.Absent,
                        )
                )
            )

        // Without wherePresent, absent frames cause failure
        val strictResult = timeSeries.evaluate { expect(signal(positionKey)).always { it > 0f } }
        assertThat(strictResult.passed).isFalse()

        // With wherePresent, absent frames are skipped
        val relaxedResult = timeSeries.evaluate {
            expect(signal(positionKey)).wherePresent().always { it > 0f }
        }
        assertThat(relaxedResult.passed).isTrue()
    }

    @Test
    fun at_singleFrameAssertion() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f, 30f)))

        val passingResult = timeSeries.evaluate {
            val secondFrame = series.fullRange.frames[1]
            expect(signal(positionKey)).at(secondFrame).isEqualTo(20f)
        }
        assertThat(passingResult.passed).isTrue()

        val failingResult = timeSeries.evaluate {
            val secondFrame = series.fullRange.frames[1]
            expect(signal(positionKey)).at(secondFrame).isEqualTo(99f)
        }
        assertThat(failingResult.passed).isFalse()
    }

    @Test
    fun isAlwaysAtMost_and_isAlwaysAtLeast() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(5f, 10f, 15f)))

        val passResult = timeSeries.evaluate {
            expect(signal(positionKey)).isAlwaysAtMost(15f)
            expect(signal(positionKey)).isAlwaysAtLeast(5f)
        }
        assertThat(passResult.passed).isTrue()

        val failMaxResult = timeSeries.evaluate { expect(signal(positionKey)).isAlwaysAtMost(12f) }
        assertThat(failMaxResult.passed).isFalse()

        val failMinResult = timeSeries.evaluate { expect(signal(positionKey)).isAlwaysAtLeast(6f) }
        assertThat(failMinResult.passed).isFalse()
    }

    @Test
    fun isAlwaysEqualTo_withFloatTolerance() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(10.0f, 10.05f, 9.95f)
                )
            )

        val passResult = timeSeries.evaluate {
            expect(signal(positionKey)).isAlwaysEqualTo(10f, comparison = FloatTolerance(0.1f))
        }
        assertThat(passResult.passed).isTrue()

        val failResult = timeSeries.evaluate { expect(signal(positionKey)).isAlwaysEqualTo(10f) }
        assertThat(failResult.passed).isFalse()
    }

    @Test
    fun monotonicity_and_constant_checks() {
        val increasing =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(1f, 2f, 2f, 3f)))
        val decreasing =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(4f, 3f, 2f, 1f)))
        val constant =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(5f, 5f, 5f)))

        val incResult = increasing.evaluate {
            expect(signal(positionKey)).isMonotonicallyIncreasing(strict = false)
        }
        assertThat(incResult.passed).isTrue()

        val strictIncResult = increasing.evaluate {
            expect(signal(positionKey)).isMonotonicallyIncreasing(strict = true)
        }
        assertThat(strictIncResult.passed).isFalse()

        val decResult = decreasing.evaluate {
            expect(signal(positionKey)).isMonotonicallyDecreasing(strict = true)
        }
        assertThat(decResult.passed).isTrue()

        val constResult = constant.evaluate { expect(signal(positionKey)).isConstant() }
        assertThat(constResult.passed).isTrue()
    }

    @Test
    fun eagerQueries_firstFrame_lastFrame_aggregates() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(10f, 20f, 30f, 20f, 10f)
                )
            )

        timeSeries.evaluate {
            val pos = signal(positionKey)

            val firstOver15 = on(pos).first { it > 15f }
            assertThat(firstOver15.index).isEqualTo(1)

            val lastOver15 = on(pos).last { it > 15f }
            assertThat(lastOver15.index).isEqualTo(3)

            val minVal = on(pos).min()
            val maxVal = on(pos).max()
            val meanVal = on(pos).mean()

            assertThat(minVal).isEqualTo(10f)
            assertThat(maxVal).isEqualTo(30f)
            assertThat(meanVal).isEqualTo(18f)
        }
    }

    @Test
    fun structuredScope_isolatesEagerQueryFailure() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(1f, 2f, 3f),
                    alphaKey to floats(1f, 1f, 1f),
                )
            )

        val result = timeSeries.evaluate {
            evaluate("Failing query scope") {
                // Eager query that fails
                on(signal(positionKey)).first { it > 100f }
                // This downstream expect should be skipped due to query abort
                expect(signal(positionKey)).always { false }
            }

            evaluate("Passing sibling scope") { expect(signal(alphaKey)).isConstant() }

            expect(signal(positionKey)).always { it > 0f }
        }

        assertThat(result.passed).isFalse()

        // 1 query fail, 2 expectation passes
        assertThat(result.checks).hasSize(3)
        val queryFail = result.checks.single { it.verdict == CheckResult.Verdict.FAILED }
        assertThat(queryFail.description).contains("Failing query scope")

        val passes = result.checks.filter { it.verdict == CheckResult.Verdict.PASSED }
        assertThat(passes).hasSize(2)
    }

    @Test
    fun within_narrowsEvaluationWindow() {
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    positionKey to floats(100f, 1f, 2f, 3f, 100f)
                )
            )

        val result = timeSeries.evaluate {
            val subRange = series.fullRange.frames[1]..series.fullRange.frames[3]
            within(subRange, "Middle segment") {
                expect(signal(positionKey)).isMonotonicallyIncreasing(strict = true)
            }
        }

        assertThat(result.passed).isTrue()
    }

    @Test
    fun truthIntegration_satisfies_writesArtifactAndThrowsWithUuid() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(1f, 2f, 3f)))

        // Passing assertion
        Truth.assertThat(timeSeries).satisfies(
            identity = anonymousEvaluation(),
            ValueCodecRegistry.Default,
        ) {
            expect(signal(positionKey)).always { it > 0f }
        }

        // Failing assertion throws AssertionError with UUID in message
        val error =
            assertFailsWith<AssertionError> {
                Truth.assertThat(timeSeries).satisfies(
                    identity = anonymousEvaluation(),
                    ValueCodecRegistry.Default,
                ) {
                    expect(signal(positionKey)).always { it > 10f }
                }
            }

        // Verify UUID is present in failure message
        val uuidRegex =
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        val match = uuidRegex.find(error.message ?: "")
        assertThat(match).isNotNull()
    }

    @Test
    fun evaluationArtifact_serialization_and_derivedSignals() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(10f, 20f, 30f)))

        val result = timeSeries.evaluate {
            val vel = signal(positionKey).velocity()
            expect(vel).wherePresent().always { it >= 0f }
        }

        assertThat(result.passed).isTrue()
        val uuid = result.artifact.identity.uuid
        assertThat(uuid).isNotEmpty()
        assertThat(result.artifact.series.featuresList).hasSize(2)
        assertThat(result.artifact.series.featuresList.map { it.name })
            .containsExactly("position", "velocity(position)")

        // Verify full byte array serialization roundtrip
        val bytes = result.artifact.toByteArray()
        val parsed = platform.test.motion.experimental.proto.EvaluationResult.parseFrom(bytes)
        assertThat(parsed.identity.uuid).isEqualTo(uuid)
        assertThat(parsed.series.featuresList).hasSize(2)
        assertThat(parsed.checksList).hasSize(1)
        assertThat(parsed.checksList[0].verdict).isEqualTo(CheckResult.Verdict.PASSED)
    }

    @Test
    fun evaluationId_named_and_testNameRuleIntegration() {
        val timeSeries =
            series(mapOf<FeatureKey<*>, List<DataPoint<*>>>(positionKey to floats(1f, 2f, 3f)))

        // Using namedEvaluation
        val namedId = namedEvaluation("customTestName")
        val result = timeSeries.evaluate(namedId) { expect(signal(positionKey)).always { it > 0f } }

        assertThat(result.passed).isTrue()
        assertThat(result.artifact.identity.uuid).isNotEmpty()
        assertThat(result.artifact.identity.name).isEqualTo("customTestName")

        // Using TestName rule extension
        val idFromRule = testName.evaluationId()
        val resultFromRule =
            timeSeries.evaluate(idFromRule) { expect(signal(positionKey)).always { it > 0f } }
        assertThat(resultFromRule.artifact.identity.name)
            .isEqualTo("evaluationId_named_and_testNameRuleIntegration")
        assertThat(resultFromRule.artifact.identity.uuid).isNotEmpty()

        // Using Truth.assertThat(timeSeries).satisfies(idFromRule)
        Truth.assertThat(timeSeries).satisfies(idFromRule, ValueCodecRegistry.Default) {
            expect(signal(positionKey)).always { it > 0f }
        }
    }

    @Test
    fun evaluate_withCustomCodecRegistry() {
        data class Point(val x: Float, val y: Float)
        val pointKey = FeatureKey<Point>("point")
        val pointCodec =
            object : ValueCodec<Point> {
                override val type: KType = typeOf<Point>()
                override val typeName: String = "Point"

                override fun encode(value: Point): Value =
                    structOf("x" to valueOf(value.x), "y" to valueOf(value.y))

                override fun decode(stored: Value): Point {
                    val s = stored.asStruct()
                    val x = s.field("x").asFloat()
                    val y = s.field("y").asFloat()
                    return Point(x, y)
                }
            }
        val customRegistry = ValueCodecRegistry(ValueCodecRegistry.Default, pointCodec)
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    pointKey to
                        listOf(DataPoint.Value(Point(1f, 2f)), DataPoint.Value(Point(3f, 4f)))
                )
            )

        val result =
            timeSeries.evaluate(identity = anonymousEvaluation(), registry = customRegistry) {
                expect(signal(pointKey)).always { it.x > 0f }
            }
        assertThat(result.passed).isTrue()
        assertThat(result.artifact.series.featuresList[0].type).isEqualTo("Point")

        Truth.assertThat(timeSeries).satisfies(
            identity = anonymousEvaluation(),
            registry = customRegistry,
        ) {
            expect(signal(pointKey)).always { it.x > 0f }
        }
    }

    @Test
    fun test_derivedSignal_duplicateLabelDeduplication() {
        val key = FeatureKey<Float>("val")
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    key to listOf(DataPoint.Value(10f), DataPoint.Value(20f))
                )
            )

        val result = timeSeries.evaluate {
            val derived1 = signal(key).map("mapped") { it * 2f }
            val derived2 = signal(key).map("mapped") { it * 2f }
            expect(derived1).at(firstFrame).isEqualTo(20f)
            expect(derived2).at(lastFrame).isEqualTo(40f)
        }

        assertThat(result.passed).isTrue()
        val featureNames = result.artifact.series.featuresList.map { it.name }
        assertThat(featureNames).containsExactly("val", "mapped")
    }

    @Test
    fun test_derivedSignal_conflictingLabelThrowsException() {
        val key = FeatureKey<Float>("val")
        val timeSeries =
            series(
                mapOf<FeatureKey<*>, List<DataPoint<*>>>(
                    key to listOf(DataPoint.Value(10f), DataPoint.Value(20f))
                )
            )

        val e =
            assertFailsWith<IllegalArgumentException> {
                timeSeries.evaluate {
                    val derived1 = signal(key).map("conflicting") { it * 2f }
                    val derived2 = signal(key).map("conflicting") { it * 3f }
                    expect(derived1).at(firstFrame).isEqualTo(20f)
                    expect(derived2).at(firstFrame).isEqualTo(30f)
                }
            }
        assertThat(e.message)
            .contains("Conflicting derived signals registered for label 'conflicting'")
    }
}
