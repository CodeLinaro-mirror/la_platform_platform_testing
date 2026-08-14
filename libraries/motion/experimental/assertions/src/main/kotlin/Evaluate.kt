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

import java.util.UUID
import org.junit.rules.TestName
import platform.test.motion.experimental.assertions.impl.evaluateImpl
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.proto.EvaluationId
import platform.test.motion.experimental.proto.EvaluationResult as ProtoEvaluationResult
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry

/**
 * Evaluates assertions and queries against this [TimeSeries] using the specified [identity] and
 * [registry].
 *
 * For most use cases, prefer using the domain-specific `evaluate` extension functions (such as
 * those in `platform.test.motion.experimental.assertions.codecs` or
 * `platform.test.motion.experimental.compose.assertions.codecs`), which supply appropriate default
 * codec registries (e.g., `ValueCodecRegistry.Default` or `ValueCodecRegistry.Compose`).
 *
 * @param identity metadata identifying the test or scenario being evaluated
 * @param registry codec registry for serializing feature values in the evaluation artifact
 * @param block lambda configuring expectations and queries inside an [EvaluationScope]
 * @return the aggregated [EvaluationResult] containing pass/fail state, diagnostic messages, and
 *   the serialized [ProtoEvaluationResult] artifact
 */
fun TimeSeries.evaluate(
    identity: EvaluationId,
    registry: ValueCodecRegistry,
    block: EvaluationScope.() -> Unit,
): EvaluationResult = evaluateImpl(identity, registry, block)

/**
 * Creates an anonymous [EvaluationId] with a generated random UUID.
 *
 * @return configured anonymous [EvaluationId]
 */
fun anonymousEvaluation(): EvaluationId =
    EvaluationId.newBuilder().setUuid(UUID.randomUUID().toString()).build()

/**
 * Creates a named [EvaluationId] with the specified [name] and a generated random UUID.
 *
 * @param name human-readable identifier or test name for this evaluation
 * @return configured named [EvaluationId]
 */
fun namedEvaluation(name: String): EvaluationId =
    EvaluationId.newBuilder().setUuid(UUID.randomUUID().toString()).setName(name).build()

/**
 * Converts a JUnit [TestName] rule into an [EvaluationId] using the test's method name as the
 * evaluation name.
 *
 * @return configured [EvaluationId]
 */
fun TestName.evaluationId(): EvaluationId = namedEvaluation(methodName ?: "")

/** Aggregated outcome of a time series evaluation. */
interface EvaluationResult {

    /** Whether all evaluated expectations and queries passed. */
    val passed: Boolean

    /** Formatted diagnostic summary detailing all failing checks and their locations. */
    val failureMessage: String

    /**
     * The full serialized evaluation result containing test identity, series, derived signals, and
     * checks.
     */
    val proto: ProtoEvaluationResult

    /** Alias for [proto]. */
    val artifact: ProtoEvaluationResult
        get() = proto

    /** All recorded check results in evaluation order. */
    val checks: List<CheckResult>
        get() = proto.checksList
}
