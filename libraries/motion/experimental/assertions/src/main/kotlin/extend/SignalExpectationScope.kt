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
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.SignalExpectation
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.Frame

/**
 * Defines a custom expectation on a [SignalExpectation].
 *
 * @param description contextual label describing the expectation
 * @param block verification logic executed within [SignalExpectationScope]
 */
fun <T> SignalExpectation<T>.defineExpectation(
    description: String,
    block: SignalExpectationScope<T>.() -> Unit,
) {
    require(this is SignalExpectationScope<T>)
    withContext(context.child(description)).run(block)
}

/**
 * Extension scope for verifying signal samples across a time window.
 *
 * @property signalView windowed view of the evaluated signal
 */
class SignalExpectationScope<T>
internal constructor(val signalView: SignalView<T>, internal val context: EvaluationContext) :
    SignalExpectation<T> {

    override fun wherePresent(): SignalExpectation<T> =
        SignalExpectationScope(signalView.withRequirePresent(false), context)

    override fun at(frame: Frame): SampleExpectation<T> =
        SampleExpectationScope(signalView, frame, context)

    /**
     * Returns a new scope bound to [context].
     *
     * @param context new evaluation context
     * @return scope with updated context
     */
    fun withContext(context: EvaluationContext): SignalExpectationScope<T> =
        SignalExpectationScope(signalView, context)

    /**
     * Evaluates [verify] for each present sample in [signalView].
     *
     * If [SignalView.requirePresent] is true, any absent frames in the window are recorded as
     * failures.
     *
     * @param verify verification block executed for each sample
     */
    fun evaluatePerFrame(verify: VerificationScope.(sample: ValueSample<T>) -> Unit) {
        if (reportMissingFrames()) return

        val failures = buildList {
            signalView.presentSamples().forEach { sample ->
                try {
                    VerificationScope.verify(sample)
                } catch (e: SampleCheckFailed) {
                    add(SampleFailure(sample.frame, sample.dataPoint, e.message))
                }
            }
        }

        context.recordCheck(signalView, failures)
    }

    /**
     * Evaluates [verify] for each pair of consecutive present samples in [signalView].
     *
     * If [SignalView.requirePresent] is true, any absent frames in the window are recorded as
     * failures.
     *
     * @param verify verification block executed for each consecutive pair
     */
    fun evaluatePerConsecutivePair(
        verify: VerificationScope.(previous: ValueSample<T>, current: ValueSample<T>) -> Unit
    ) {
        if (reportMissingFrames()) return

        val failures = buildList {
            signalView.presentSamples().zipWithNext().forEach { (prev, curr) ->
                try {
                    VerificationScope.verify(prev, curr)
                } catch (e: SampleCheckFailed) {
                    add(SampleFailure(curr.frame, curr.dataPoint, e.message))
                }
            }
        }
        context.recordCheck(signalView, failures)
    }

    private fun reportMissingFrames(): Boolean {
        if (!signalView.requirePresent) return false
        val absentFrames = signalView.absentFrames()
        if (absentFrames.isEmpty()) return false
        context.recordCheck(
            signalView,
            absentFrames.map { SampleFailure(it, DataPoint.Absent, "sample was absent") },
        )
        return true
    }
}

/**
 * Defines a new [SignalExpectationScope] over a transformed version of this signal view.
 *
 * @param description evaluation path step describing the transformation
 * @param transform function mapping the underlying [Signal] to a new derived signal
 * @param block verification block executed against the transformed signal
 */
fun <T, R> SignalExpectation<T>.defineExpectationOnTransformed(
    description: String,
    transform: (Signal<T>) -> Signal<R>,
    block: SignalExpectationScope<R>.() -> Unit,
) {
    require(this is SignalExpectationScope<T>)

    val transformedView =
        SignalView(transform(signalView.signal), signalView.window, signalView.requirePresent)

    SignalExpectationScope(transformedView, context.child(description)).run(block)
}
