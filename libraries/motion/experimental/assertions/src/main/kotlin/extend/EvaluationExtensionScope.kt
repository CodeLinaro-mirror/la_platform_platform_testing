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

import platform.test.motion.experimental.assertions.EvaluationScope
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.proto.EvaluationId
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry

/**
 * Opens an extension block on [EvaluationScope] giving access to [EvaluationExtensionScope]
 * metadata, codecs, and context.
 *
 * @param block extension logic to execute
 */
inline fun <R> EvaluationScope.extend(block: EvaluationExtensionScope.() -> R): R {
    require(this is EvaluationExtensionScope) {
        "Unsupported EvaluationScope implementation: ${this::class}"
    }
    return block()
}

/**
 * Extension scope that provides access to [EvaluationContext], [EvaluationId], and
 * [ValueCodecRegistry] for sublibraries extending the evaluation DSL (such as golden assertions).
 */
interface EvaluationExtensionScope : EvaluationScope {

    /** The evaluation context for registering signals and recording check results. */
    val context: EvaluationContext

    /** The evaluation identity (UUID and optional name). */
    val identity: EvaluationId

    /** The codec registry used for serializing and deserializing feature and signal values. */
    val registry: ValueCodecRegistry
}

/** Context for recording verification checks and registering evaluated signals. */
interface EvaluationContext {

    /** Hierarchical path of parent scope descriptions. */
    val path: List<String>

    /** The description of the innermost scope. */
    val currentDescription: String
        get() = path.lastOrNull() ?: ""

    /** Registers [signal] so its samples are included in the evaluation artifact series. */
    fun registerSignal(signal: Signal<*>)

    /** Records an arbitrary [CheckResult] in the evaluation ledger. */
    fun recordCheck(checkResult: CheckResult)

    /** Records expectation check results for [signalView] with sample-level [failures]. */
    fun recordCheck(signalView: SignalView<*>, failures: List<SampleFailure<*>>)

    /** Records an eager query failure in the evaluation ledger. */
    fun recordQueryFailure(description: String, signalView: SignalView<*>, reason: String)

    /** Records a general scope failure in the evaluation ledger. */
    fun recordScopeFailure(description: String, reason: String)

    /** Creates a child context nested under [name]. */
    fun child(name: String): EvaluationContext
}
