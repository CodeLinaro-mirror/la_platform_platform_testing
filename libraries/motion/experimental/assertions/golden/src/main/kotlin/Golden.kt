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

package platform.test.motion.experimental.assertions.golden

import platform.test.motion.experimental.assertions.EvaluationScope
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.comparison.Comparison
import platform.test.motion.experimental.assertions.extend.extend
import platform.test.motion.experimental.assertions.golden.impl.evaluateGoldenImpl
import platform.test.screenshot.GoldenPathManager

/**
 * Asserts that the signals included in [spec] match a previously captured motion golden file.
 *
 * When evaluated:
 * 1. The ambient evaluation window applies to sample collection.
 * 2. An in-memory [platform.test.motion.experimental.timeseries.TimeSeries] is created containing
 *    all included signals.
 * 3. The golden reference is loaded from assets or filesystem using [goldenPathManager].
 * 4. A [platform.test.motion.experimental.proto.CheckResult] is added with the
 *    [platform.test.motion.experimental.proto.CheckResult.Golden] sub-message containing actual,
 *    reference, and comparison results.
 * 5. Failures (missing golden or mismatched values) are recorded in the evaluation ledger without
 *    aborting subsequent assertions.
 *
 * @param goldenPathManager path manager for resolving and loading goldens
 * @param name optional name of the golden file (defaults to the evaluation name or "golden")
 * @param spec builder block specifying which signals to include and their comparison rules
 */
fun EvaluationScope.golden(
    goldenPathManager: GoldenPathManager,
    name: String? = null,
    spec: GoldenScope.() -> Unit,
) = extend { evaluateGoldenImpl(goldenPathManager, name, spec) }

/**
 * Scope for configuring which signals and comparisons to include in a motion golden verification.
 */
interface GoldenScope {

    /**
     * Includes [signal] in the golden time series using [comparison] for verification.
     *
     * @param signal target signal to record and assert against golden
     * @param comparison comparison strategy for evaluating sample equality (defaults to exact
     *   equality)
     */
    fun <T> include(signal: Signal<T>, comparison: Comparison<T> = Comparison.Default)
}
