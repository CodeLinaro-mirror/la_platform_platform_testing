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

package platform.test.motion.experimental.timeseries.recording

import platform.test.motion.experimental.timeseries.CreateDataPointScope
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey

/**
 * Scope used during the declaration phase to configure feature sampling rules for targets of type
 * [S].
 *
 * Scopes are executed exactly once when building the sampling plan. The registered [feature]
 * extractors and [on] resolution lambdas are then evaluated repeatedly on every recorded frame.
 *
 * @param S the type of the target object being sampled in this scope
 */
interface FrameSampleScope<S> {
    /**
     * Registers a feature column for [key] by running [extractor] against this scope's target on
     * every frame.
     *
     * [extractor] runs within [CreateDataPointScope], allowing it to call
     * [CreateDataPointScope.absent] if the value cannot be extracted at a particular frame.
     *
     * @param T the sampled feature value type
     * @param key the feature key identifier
     * @param extractor extraction lambda executed per frame on target object [S]
     */
    fun <T> feature(key: FeatureKey<T>, extractor: CreateDataPointScope.(S) -> T)

    /**
     * Declares nested features for a related child object [U] resolved from target [S].
     *
     * [resolve] is evaluated on every recorded frame. If it returns `null` (e.g. if the child
     * component is not attached or present), all features declared inside [block] are automatically
     * recorded as [DataPoint.Absent] for that frame.
     *
     * @param U the non-nullable child target object type
     * @param resolve resolution lambda evaluated per frame to obtain child object [U] or `null`
     * @param block declaration block configuring features on [FrameSampleScope] of [U]
     */
    fun <U : Any> on(resolve: (S) -> U?, block: FrameSampleScope<U>.() -> Unit)
}

/**
 * A functional specification of feature sampling rules for a root subject under test of type [R].
 *
 * FrameSampler provides a source-agnostic contract to extract multivariate time-series data from
 * any test subject (such as a Compose node, View hierarchy, or custom simulation).
 *
 * Samplers are composable using [plus] or [FrameSampler.of].
 *
 * @param R the root subject under test type
 */
fun interface FrameSampler<R> {
    /**
     * Declares features and nested scopes on the given [FrameSampleScope] during the plan creation
     * phase.
     */
    fun FrameSampleScope<R>.declareSamples()

    /**
     * Combines this sampler with [other] into a single composite sampler.
     *
     * @param other sampler to combine with this one
     * @return a new [FrameSampler] that runs declarations from both this sampler and [other]
     */
    operator fun plus(other: FrameSampler<R>): FrameSampler<R> = of(this, other)

    companion object {
        /**
         * Creates an empty [FrameSampler] that records no features.
         *
         * @param T the root subject type
         * @return an empty sampler
         */
        fun <T> of() = FrameSampler<T> {}

        /**
         * Returns [first] unchanged.
         *
         * @param T the root subject type
         * @param first the sampler to return
         * @return [first]
         */
        fun <T> of(first: FrameSampler<T>) = first

        /**
         * Combines two samplers into a single composite [FrameSampler].
         *
         * @param T the root subject type
         * @param first the first sampler
         * @param second the second sampler
         * @return combined sampler evaluating declarations from both [first] and [second]
         */
        fun <T> of(first: FrameSampler<T>, second: FrameSampler<T>) = FrameSampler {
            first.run { declareSamples() }
            second.run { declareSamples() }
        }

        /**
         * Combines multiple [samplers] into a single composite [FrameSampler].
         *
         * @param T the root subject type
         * @param samplers array of samplers to combine
         * @return combined sampler evaluating declarations from all provided [samplers]
         */
        fun <T> of(vararg samplers: FrameSampler<T>) = FrameSampler {
            samplers.forEach { it.run { declareSamples() } }
        }
    }
}
