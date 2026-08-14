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

package platform.test.motion.experimental.assertions.comparison

import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.max

/**
 * Floating-point comparison strategy with absolute and float-math (ULP) tolerance support.
 *
 * @property tolerance maximum allowed absolute difference. Must be finite and non-negative.
 */
class FloatTolerance(val tolerance: Float = 0f) : Comparison<Float> {
    init {
        require(tolerance.isFinite() && tolerance >= 0f) { "Invalid tolerance: $tolerance" }
    }

    override fun compare(actual: Float, expected: Float): Boolean =
        isWithinTolerance(actual, expected, tolerance)

    override fun describe(actual: Float, expected: Float): String =
        if (tolerance > 0f) {
            "expected $expected (±$tolerance), was $actual"
        } else {
            "expected $expected, was $actual"
        }

    companion object {
        private const val MAX_ULPS = 10

        /** Exact floating-point comparison allowing only standard float-math rounding errors. */
        val Exact: FloatTolerance = FloatTolerance(0f)

        /**
         * Returns whether [a] and [b] are within [tolerance] of each other (or within float-math
         * rounding tolerance).
         *
         * `NaN` values are considered equal to `NaN`.
         *
         * @param a first float value
         * @param b second float value
         * @param tolerance maximum allowed absolute difference. Must be finite and non-negative.
         * @return `true` if values are equal within tolerance, `false` otherwise
         * @throws IllegalArgumentException if [tolerance] is negative or non-finite
         */
        fun isWithinTolerance(a: Float, b: Float, tolerance: Float = 0f): Boolean {
            require(tolerance.isFinite() && tolerance >= 0) { "Invalid tolerance: $tolerance" }

            if (a == b) return true
            if (a.isNaN() && b.isNaN()) return true

            val diff = abs(a - b)
            if (diff <= tolerance) return true

            return isWithinFloatMathTolerance(
                diff,
                largerValue = max(a.absoluteValue, b.absoluteValue),
            )
        }

        private fun isWithinFloatMathTolerance(diff: Float, largerValue: Float): Boolean =
            diff.isFinite() && largerValue.isFinite() && diff <= Math.ulp(largerValue) * MAX_ULPS
    }
}
