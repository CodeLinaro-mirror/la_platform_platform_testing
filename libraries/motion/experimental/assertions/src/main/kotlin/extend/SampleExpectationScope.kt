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

package platform.test.motion.experimental.assertions.extend

import platform.test.motion.experimental.assertions.SampleExpectation
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.Frame
import platform.test.motion.experimental.timeseries.isAbsent

/**
 * Defines a custom expectation on a single [SampleExpectation].
 *
 * @param description contextual label describing the expectation
 * @param block verification logic executed within [SampleExpectationScope]
 */
fun <T> SampleExpectation<T>.defineExpectation(
    description: String,
    block: SampleExpectationScope<T>.() -> Unit,
) {
    require(this is SampleExpectationScope<T>)
    withContext(context.child(description)).run(block)
}

/**
 * Extension scope for verifying a single [DataPoint] sample within an expectation.
 *
 * @property signalView underlying signal view containing the frame
 */
class SampleExpectationScope<T>
internal constructor(
    val signalView: SignalView<T>,
    internal val frame: Frame,
    internal val context: EvaluationContext,
) : SampleExpectation<T> {

    /** The sampled data point at [frame]. */
    val dataPoint: DataPoint<T>
        get() = signalView[frame]

    /**
     * Returns a new scope bound to [context].
     *
     * @param context new evaluation context
     * @return scope with updated context
     */
    fun withContext(context: EvaluationContext): SampleExpectationScope<T> =
        SampleExpectationScope(signalView, frame, context)

    /**
     * Verifies the sample at [frame] against the rules defined in [verify].
     *
     * If the sample is absent and [SignalView.requirePresent] is true, a failure is recorded. If
     * the sample is absent and [SignalView.requirePresent] is false, verification is skipped. When
     * present, [verify] is executed with the guaranteed [ValueSample].
     *
     * @param verify verification logic executed within [VerificationScope]
     */
    fun verify(verify: VerificationScope.(sample: ValueSample<T>) -> Unit) {
        val dataPoint = dataPoint
        val failures = mutableListOf<SampleFailure<T>>()

        if (dataPoint.isAbsent()) {
            if (signalView.requirePresent) {
                failures.add(SampleFailure(frame, dataPoint, "sample was absent"))
            }
        } else {
            @Suppress("UNCHECKED_CAST") val sample = Sample(frame, dataPoint as DataPoint.Value<T>)
            try {
                VerificationScope.verify(sample)
            } catch (e: SampleCheckFailed) {
                failures.add(SampleFailure(frame, dataPoint, e.message))
            }
        }

        context.recordCheck(signalView, failures)
    }
}
