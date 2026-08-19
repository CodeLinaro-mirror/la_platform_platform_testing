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

package platform.test.motion.experimental.assertions.impl

import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.extend.EvaluationContext
import platform.test.motion.experimental.assertions.extend.SampleFailure
import platform.test.motion.experimental.assertions.extend.SignalView
import platform.test.motion.experimental.proto.CheckResult

class EvaluationLedger {
    private val _checks = mutableListOf<CheckResult>()
    private val _registeredSignals = mutableSetOf<Signal<*>>()

    val checks: List<CheckResult>
        get() = _checks

    val failedChecks: List<CheckResult>
        get() = _checks.filter {
            it.verdict == CheckResult.Verdict.FAILED ||
                it.verdict == CheckResult.Verdict.MISSING_REFERENCE
        }

    val registeredSignals: Set<Signal<*>>
        get() = _registeredSignals

    fun registerSignal(signal: Signal<*>) {
        _registeredSignals.add(signal)
    }

    fun recordCheck(checkResult: CheckResult) {
        _checks.add(checkResult)
    }

    fun recordExpectation(
        description: String,
        path: List<String>,
        signalView: SignalView<*>,
        failures: List<SampleFailure<*>>,
    ) {
        registerSignal(signalView.signal)
        val fullDescription = (path + description).filter { it.isNotEmpty() }.joinToString(" -> ")
        val builder =
            CheckResult.newBuilder()
                .setDescription(fullDescription)
                .setFeatureName(signalView.signal.label)
                .setWindowStartIndex(signalView.window.start.index)
                .setWindowEndIndex(signalView.window.endInclusive.index)

        if (failures.isEmpty()) {
            builder.setVerdict(CheckResult.Verdict.PASSED)
        } else {
            builder.setVerdict(CheckResult.Verdict.FAILED)
            failures.forEach { f ->
                builder.addFacts(
                    CheckResult.Fact.newBuilder()
                        .setFrameIndex(f.frame.index)
                        .setDetail("${f.message} (value was ${f.dataPoint})")
                )
            }
        }
        _checks.add(builder.build())
    }

    fun recordQueryFailure(
        path: List<String>,
        description: String,
        signalView: SignalView<*>,
        reason: String,
    ) {
        registerSignal(signalView.signal)
        val fullDescription = (path + description).filter { it.isNotEmpty() }.joinToString(" -> ")
        val builder =
            CheckResult.newBuilder()
                .setDescription(fullDescription)
                .setFeatureName(signalView.signal.label)
                .setWindowStartIndex(signalView.window.start.index)
                .setWindowEndIndex(signalView.window.endInclusive.index)
                .setVerdict(CheckResult.Verdict.FAILED)
                .addFacts(
                    CheckResult.Fact.newBuilder()
                        .setFrameIndex(signalView.window.start.index)
                        .setDetail("Query '$description' failed: $reason")
                )
        _checks.add(builder.build())
    }

    fun recordScopeFailure(path: List<String>, description: String, reason: String) {
        val fullDescription = (path + description).filter { it.isNotEmpty() }.joinToString(" -> ")
        val builder =
            CheckResult.newBuilder()
                .setDescription(fullDescription)
                .setVerdict(CheckResult.Verdict.FAILED)
                .addFacts(CheckResult.Fact.newBuilder().setDetail(reason))
        _checks.add(builder.build())
    }
}

internal class EvaluationContextImpl(
    override val path: List<String>,
    internal val ledger: EvaluationLedger,
) : EvaluationContext {

    override fun registerSignal(signal: Signal<*>) {
        ledger.registerSignal(signal)
    }

    override fun recordCheck(checkResult: CheckResult) {
        ledger.recordCheck(checkResult)
    }

    override fun recordCheck(signalView: SignalView<*>, failures: List<SampleFailure<*>>) {
        val parentPath = if (path.isNotEmpty()) path.dropLast(1) else emptyList()
        ledger.recordExpectation(currentDescription, parentPath, signalView, failures)
    }

    override fun recordQueryFailure(
        description: String,
        signalView: SignalView<*>,
        reason: String,
    ) {
        ledger.recordQueryFailure(path, description, signalView, reason)
    }

    override fun recordScopeFailure(description: String, reason: String) {
        ledger.recordScopeFailure(path, description, reason)
    }

    override fun child(name: String): EvaluationContext = EvaluationContextImpl(path + name, ledger)
}
