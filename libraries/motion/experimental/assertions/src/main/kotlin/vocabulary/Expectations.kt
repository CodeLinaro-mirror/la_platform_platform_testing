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

package platform.test.motion.experimental.assertions.vocabulary

import platform.test.motion.experimental.assertions.SampleExpectation
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.SignalExpectation
import platform.test.motion.experimental.assertions.comparison.Comparison
import platform.test.motion.experimental.assertions.comparison.FloatTolerance
import platform.test.motion.experimental.assertions.extend.defineExpectation
import platform.test.motion.experimental.assertions.extend.defineExpectationOnTransformed
import platform.test.motion.experimental.assertions.extend.value

/**
 * Asserts that [predicate] holds true for every present sample in the evaluation window.
 *
 * @param description contextual label describing the asserted condition
 * @param predicate condition evaluated for each sample
 */
fun <T> SignalExpectation<T>.always(
    description: String = "always <predicate>",
    predicate: (T) -> Boolean,
) =
    defineExpectation(description) {
        evaluatePerFrame { sample -> expect(predicate(sample.value)) { "was ${sample.value}" } }
    }

/**
 * Asserts that sample values are monotonically increasing across consecutive frames.
 *
 * @param strict whether consecutive values must be strictly greater (`<`) rather than
 *   non-decreasing (`<=`)
 */
fun <T : Comparable<T>> SignalExpectation<T>.isMonotonicallyIncreasing(strict: Boolean = false) =
    defineExpectation("is monotonically increasing${if (strict) " (strict)" else ""}") {
        evaluatePerConsecutivePair { prev, curr ->
            val ok = if (strict) prev.value < curr.value else prev.value <= curr.value
            expect(ok) { "expected ${prev.value} ${if (strict) "<" else "<="} ${curr.value}" }
        }
    }

/**
 * Asserts that sample values are monotonically decreasing across consecutive frames.
 *
 * @param strict whether consecutive values must be strictly less (`>`) rather than non-increasing
 *   (`>=`)
 */
fun <T : Comparable<T>> SignalExpectation<T>.isMonotonicallyDecreasing(strict: Boolean = false) =
    defineExpectation("is monotonically decreasing${if (strict) " (strict)" else ""}") {
        evaluatePerConsecutivePair { prev, curr ->
            val ok = if (strict) prev.value > curr.value else prev.value >= curr.value
            expect(ok) { "expected ${prev.value} ${if (strict) ">" else ">="} ${curr.value}" }
        }
    }

/** Asserts that sample values remain constant across all consecutive frames. */
fun <T> SignalExpectation<T>.isConstant() =
    defineExpectation("is constant") {
        evaluatePerConsecutivePair { prev, curr ->
            expect(prev.value == curr.value) { "expected ${prev.value} == ${curr.value}" }
        }
    }

/**
 * Asserts that this sample is present and equal to [expected] according to [comparison].
 *
 * @param expected target value to compare against
 * @param comparison comparison strategy (defaults to [Comparison.Default])
 * @param description contextual label describing the expected equality
 */
fun <T> SampleExpectation<T>.isEqualTo(
    expected: T,
    description: String = "is equal to $expected",
    comparison: Comparison<T> = Comparison.Default,
) =
    defineExpectation(description) {
        verify { sample ->
            expect(comparison.compare(sample.value, expected)) {
                comparison.describe(sample.value, expected)
            }
        }
    }

/**
 * Asserts that this floating-point sample is present and equal to [expected] within [comparison].
 *
 * @param expected target value to compare against
 * @param comparison floating-point tolerance strategy (defaults to [FloatTolerance.Exact])
 * @param description contextual label describing the expected equality
 */
fun SampleExpectation<Float>.isEqualTo(
    expected: Float,
    description: String = "is equal to $expected",
    comparison: FloatTolerance = FloatTolerance.Exact,
) = isEqualTo(expected, description, comparison as Comparison<Float>)

/**
 * Asserts that all present samples in the evaluation window are equal to [expected] according to
 * [comparison].
 *
 * @param expected target value to compare against
 * @param comparison comparison strategy (defaults to [Comparison.Default])
 * @param description contextual label describing the asserted equality
 */
fun <T> SignalExpectation<T>.isAlwaysEqualTo(
    expected: T,
    description: String = "is always equal to $expected",
    comparison: Comparison<T> = Comparison.Default,
) =
    defineExpectation(description) {
        evaluatePerFrame { sample ->
            expect(comparison.compare(sample.value, expected)) {
                comparison.describe(sample.value, expected)
            }
        }
    }

/**
 * Asserts that all present samples in the evaluation window are equal to [expected] within
 * [comparison].
 *
 * @param expected target value to compare against
 * @param description contextual label describing the asserted equality
 * @param comparison floating-point tolerance strategy (defaults to [FloatTolerance.Exact])
 */
fun SignalExpectation<Float>.isAlwaysEqualTo(
    expected: Float,
    description: String = "is always equal to $expected",
    comparison: FloatTolerance = FloatTolerance.Exact,
) = isAlwaysEqualTo(expected, description, comparison as Comparison<Float>)

/** Samplewise equality with another signal. */
fun <T> SignalExpectation<T>.isEqualTo(
    other: Signal<T>,
    description: String = "is always equal to [${other.label}]",
    comparison: Comparison<T> = Comparison.Default,
) =
    defineExpectationOnTransformed(
        description,
        transform = { zip(it, other, label = it.label) { a, b -> a to b } },
    ) {
        evaluatePerFrame { sample ->
            val a = sample.value.first
            val b = sample.value.second
            expect(comparison.compare(a, b)) { comparison.describe(a, b) }
        }
    }

/** Samplewise equality with another signal. */
fun SignalExpectation<Float>.isEqualTo(
    other: Signal<Float>,
    description: String = "is always equal to [${other.label}]",
    comparison: FloatTolerance = FloatTolerance.Exact,
) = isEqualTo(other, description, comparison as Comparison<Float>)

/**
 * Asserts that all present samples in the evaluation window are less than or equal to [max].
 *
 * @param max maximum allowed value
 * @param description contextual label describing the asserted upper bound
 */
fun <T : Comparable<T>> SignalExpectation<T>.isAlwaysAtMost(
    max: T,
    description: String = "is always at most $max",
) =
    defineExpectation(description) {
        evaluatePerFrame { sample ->
            expect(sample.value <= max) { "expected <= $max but was ${sample.value}" }
        }
    }

/**
 * Asserts that all present samples in the evaluation window are greater than or equal to [min].
 *
 * @param min minimum allowed value
 * @param description contextual label describing the asserted lower bound
 */
fun <T : Comparable<T>> SignalExpectation<T>.isAlwaysAtLeast(
    min: T,
    description: String = "is always at least $min",
) =
    defineExpectation(description) {
        evaluatePerFrame { sample ->
            expect(sample.value >= min) { "expected >= $min but was ${sample.value}" }
        }
    }
