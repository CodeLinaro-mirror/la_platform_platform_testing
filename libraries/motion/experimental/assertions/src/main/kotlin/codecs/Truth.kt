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

package platform.test.motion.experimental.assertions.codecs

import platform.test.motion.experimental.assertions.EvaluationResult
import platform.test.motion.experimental.assertions.EvaluationScope
import platform.test.motion.experimental.assertions.TimeSeriesSubject
import platform.test.motion.experimental.assertions.anonymousEvaluation
import platform.test.motion.experimental.assertions.evaluate
import platform.test.motion.experimental.proto.EvaluationId
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry
import platform.test.motion.experimental.timeseries.persistence.codecs.Default

/**
 * Asserts that this [TimeSeries] satisfies [block] using [ValueCodecRegistry.Default].
 *
 * @param identity evaluation identifier, defaults to an anonymous random UUID
 * @param block evaluation block containing expectations and queries
 */
fun TimeSeriesSubject.satisfies(
    identity: EvaluationId = anonymousEvaluation(),
    block: EvaluationScope.() -> Unit,
) {
    satisfies(identity, ValueCodecRegistry.Default, block)
}

/**
 * Evaluates [block] against this [TimeSeries] using [ValueCodecRegistry.Default].
 *
 * @param identity evaluation identifier, defaults to an anonymous random UUID
 * @param block evaluation block containing expectations and queries
 * @return aggregated evaluation result
 */
fun TimeSeries.evaluate(
    identity: EvaluationId = anonymousEvaluation(),
    block: EvaluationScope.() -> Unit,
): EvaluationResult = evaluate(identity, ValueCodecRegistry.Default, block)
