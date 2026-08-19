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

@file:OptIn(ExperimentalContracts::class)

package platform.test.motion.experimental.assertions.extend

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.Frame

/** Scope for performing sample-level checks within an expectation evaluation. */
object VerificationScope {

    /**
     * Fails the sample verification with [message].
     *
     * @param message descriptive explanation of why the sample check failed
     * @throws SampleCheckFailed always thrown to signal verification failure for this sample
     */
    fun fail(message: String): Nothing = throw SampleCheckFailed(message)

    /**
     * Asserts that [condition] is true, or fails the sample verification with [lazyMessage].
     *
     * @param condition boolean condition to verify
     * @param lazyMessage supplier producing the failure explanation if [condition] is false
     */
    fun expect(condition: Boolean, lazyMessage: () -> String) {
        contract { returns() implies condition }
        if (!condition) {
            fail(lazyMessage())
        }
    }
}

internal class SampleCheckFailed(override val message: String) :
    RuntimeException(null, null, false, false)

/**
 * Diagnostic failure recorded for a single sample at [frame].
 *
 * @property frame frame where the failure occurred
 * @property dataPoint sampled data point at [frame]
 * @property message explanation of the check failure
 */
data class SampleFailure<T>(val frame: Frame, val dataPoint: DataPoint<T>, val message: String)
