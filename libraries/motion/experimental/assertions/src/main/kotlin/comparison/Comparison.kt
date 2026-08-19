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

/**
 * Strategy for comparing an actual sampled value against an expected reference value.
 *
 * @param T value type being compared
 */
fun interface Comparison<in T> {

    /**
     * Returns `true` if [actual] matches [expected] according to this comparison strategy.
     *
     * @param actual actual sampled value
     * @param expected expected reference value
     * @return whether the values match
     */
    fun compare(actual: T, expected: T): Boolean

    /**
     * Returns a human-readable diagnostic description of the comparison failure.
     *
     * @param actual actual sampled value
     * @param expected expected reference value
     * @return formatted difference message
     */
    fun describe(actual: T, expected: T): String = "expected $expected, was $actual"

    /** Default exact equality comparison strategy using [Any.equals]. */
    object Default : Comparison<Any?> {
        override fun compare(actual: Any?, expected: Any?): Boolean = actual == expected

        override fun describe(actual: Any?, expected: Any?): String =
            "expected $expected, was $actual"
    }
}
