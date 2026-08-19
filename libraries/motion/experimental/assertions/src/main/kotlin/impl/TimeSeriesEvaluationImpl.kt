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

import platform.test.motion.experimental.assertions.EvaluationResult
import platform.test.motion.experimental.assertions.EvaluationScope
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.SignalExpectation
import platform.test.motion.experimental.assertions.SignalQuery
import platform.test.motion.experimental.assertions.extend.EvaluationContext
import platform.test.motion.experimental.assertions.extend.EvaluationExtensionScope
import platform.test.motion.experimental.assertions.extend.QueryFailedException
import platform.test.motion.experimental.assertions.extend.SignalExpectationScope
import platform.test.motion.experimental.assertions.extend.SignalQueryScope
import platform.test.motion.experimental.assertions.extend.SignalView
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.proto.EvaluationId
import platform.test.motion.experimental.proto.EvaluationResult as ProtoEvaluationResult
import platform.test.motion.experimental.timeseries.FrameRange
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.encodeFeature
import platform.test.motion.experimental.timeseries.persistence.toProto

fun TimeSeries.evaluateImpl(
    identity: EvaluationId,
    registry: ValueCodecRegistry,
    block: EvaluationScope.() -> Unit,
): EvaluationResult {
    val ledger = EvaluationLedger()
    val rootContext = EvaluationContextImpl(emptyList(), ledger)
    val rootScope = EvaluationScopeImpl(this, this.fullRange, identity, registry, rootContext)
    try {
        rootScope.block()
    } catch (e: QueryFailedException) {
        rootContext.recordQueryFailure(e.queryDescription, e.signalView, e.reason)
    }

    val seriesBuilder = this.toProto(registry).toBuilder()

    val baseFeatureNames = this.keys.map { it.name }.toSet()
    ledger.registeredSignals
        .filter { it.label !in baseFeatureNames }
        .filter { registry.codecFor<Any?>(it.type) != null }
        .groupBy { it.label }
        .forEach { (label, signals) ->
            val firstSignal = signals.first()
            val firstSamples = this.fullRange.frames.map { firstSignal[it] }
            for (otherSignal in signals.drop(1)) {
                val otherSamples = this.fullRange.frames.map { otherSignal[it] }
                require(otherSignal.type == firstSignal.type && otherSamples == firstSamples) {
                    "Conflicting derived signals registered for label '$label': " +
                        "multiple derivations produced differing types or sample sequences across frames."
                }
            }
            val codec = registry.requireCodec<Any?>(firstSignal.type)
            seriesBuilder.addFeatures(encodeFeature(label, firstSamples, codec))
        }

    val protoResult =
        ProtoEvaluationResult.newBuilder()
            .apply {
                this.identity = identity
                series = seriesBuilder.build()
                ledger.checks.forEach { check -> addChecks(check) }
            }
            .build()
    return EvaluationResultImpl(protoResult, this)
}

internal class EvaluationScopeImpl(
    override val series: TimeSeries,
    override val window: FrameRange,
    override val identity: EvaluationId,
    override val registry: ValueCodecRegistry,
    override val context: EvaluationContext,
) : EvaluationExtensionScope {

    override fun evaluate(description: String, block: EvaluationScope.() -> Unit) {
        val childContext = context.child(description)
        val childScope = EvaluationScopeImpl(series, window, identity, registry, childContext)
        try {
            childScope.block()
        } catch (e: QueryFailedException) {
            childContext.recordQueryFailure(e.queryDescription, e.signalView, e.reason)
        }
    }

    override fun within(
        range: FrameRange,
        description: String?,
        block: EvaluationScope.() -> Unit,
    ) {
        require(range in window) {
            "nested window ($range) escapes the current ambient window ($window)"
        }
        val childContext = if (description != null) context.child(description) else context
        val childScope = EvaluationScopeImpl(series, range, identity, registry, childContext)
        try {
            childScope.block()
        } catch (e: QueryFailedException) {
            childContext.recordQueryFailure(e.queryDescription, e.signalView, e.reason)
        }
    }

    override fun <T> expect(signal: Signal<T>): SignalExpectation<T> {
        return SignalExpectationScope(SignalView(signal, window), context)
    }

    override fun <T> on(signal: Signal<T>): SignalQuery<T> {
        return SignalQueryScope(SignalView(signal, window), context)
    }
}

internal class EvaluationResultImpl(
    override val proto: ProtoEvaluationResult,
    private val series: TimeSeries,
) : EvaluationResult {

    override val artifact: ProtoEvaluationResult
        get() = proto

    override val passed: Boolean
        get() =
            proto.checksList.none {
                it.verdict == CheckResult.Verdict.FAILED ||
                    it.verdict == CheckResult.Verdict.MISSING_REFERENCE
            }

    override val failureMessage: String
        get() = buildString {
            val failures =
                proto.checksList.filter {
                    it.verdict == CheckResult.Verdict.FAILED ||
                        it.verdict == CheckResult.Verdict.MISSING_REFERENCE
                }
            if (failures.isEmpty()) return@buildString

            val uuid = proto.identity.uuid
            val nameStr = if (proto.identity.name.isNotEmpty()) " (${proto.identity.name})" else ""
            appendLine("Evaluation failed [UUID: $uuid$nameStr]:")
            appendLine("${failures.size} of ${proto.checksCount} checks failed:")
            failures.forEach { check ->
                val featureStr =
                    if (check.featureName.isNotEmpty()) " on ${check.featureName}" else ""
                val verdictStr =
                    if (check.verdict == CheckResult.Verdict.MISSING_REFERENCE)
                        " [MISSING REFERENCE]"
                    else ""
                appendLine("  ✗ ${check.description}$featureStr$verdictStr:")
                check.factsList.forEach { fact ->
                    if (fact.hasFrameIndex()) {
                        val frameTime = series.frameTimes.getOrNull(fact.frameIndex)
                        val timeStr = if (frameTime != null) " ($frameTime)" else ""
                        appendLine("      - Frame ${fact.frameIndex}$timeStr: ${fact.detail}")
                    } else {
                        appendLine("      - ${fact.detail}")
                    }
                }
            }
        }
}
