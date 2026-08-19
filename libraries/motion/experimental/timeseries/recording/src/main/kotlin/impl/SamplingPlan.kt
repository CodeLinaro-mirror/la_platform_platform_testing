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

package platform.test.motion.experimental.timeseries.recording.impl

import platform.test.motion.experimental.timeseries.CreateDataPointScope
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.recording.FrameSampleScope
import platform.test.motion.experimental.timeseries.recording.FrameSampler
import platform.test.motion.experimental.timeseries.toDataPoint

/**
 * An individual compiled feature extraction entry binding a [FeatureKey] to a sampling function.
 *
 * @param R the root subject under test type
 * @property key the feature key identifier
 * @property sample frame-time function evaluating the root subject to produce a [DataPoint]
 */
internal data class FeatureSampling<R>(val key: FeatureKey<*>, val sample: (R) -> DataPoint<*>)

/**
 * Compiled list of feature extractions executed on every recorded frame.
 *
 * @param R the root subject under test type
 */
internal typealias SamplingPlan<R> = List<FeatureSampling<R>>

/**
 * Compiles a [SamplingPlan] by evaluating [sampler] declarations once.
 *
 * Scopes and blocks run once during plan construction, while registered extractors and resolvers
 * are compiled into frame-time functions executed on every sample.
 *
 * Enforces that no duplicate [FeatureKey] instances or conflicting key names are declared.
 *
 * @param R the root subject under test type
 * @param sampler declaration specification to evaluate
 * @return compiled list of feature samplers
 * @throws IllegalArgumentException if duplicate keys or duplicate key names are registered
 */
internal fun <R> createSamplingPlan(sampler: FrameSampler<R>): SamplingPlan<R> {
    return buildList {
        RecordSampleScopeImpl { key, sample ->
                require(none { it.key === key }) { "feature [${key.name}] declared twice" }
                require(none { it.key.name == key.name }) {
                    "two distinct keys share the name [${key.name}]"
                }
                add(FeatureSampling(key, sample))
            }
            .apply { with(sampler) { declareSamples() } }
    }
}

/**
 * Concrete implementation of [FrameSampleScope] recording feature extraction rules during plan
 * compilation.
 *
 * @param S the target subject type evaluated by this scope
 * @property register callback to record a compiled feature key and its frame-time extraction lambda
 */
private class RecordSampleScopeImpl<S>(
    private val register: (FeatureKey<*>, (S) -> DataPoint<*>) -> Unit
) : FrameSampleScope<S> {

    override fun <T> feature(key: FeatureKey<T>, extractor: CreateDataPointScope.(S) -> T) {
        register(key) { target -> target.toDataPoint(extractor) }
    }

    override fun <U : Any> on(resolve: (S) -> U?, block: FrameSampleScope<U>.() -> Unit) {
        RecordSampleScopeImpl { key, sample ->
                register(key) { target -> resolve(target)?.let { sample(it) } ?: DataPoint.Absent }
            }
            .block()
    }
}
