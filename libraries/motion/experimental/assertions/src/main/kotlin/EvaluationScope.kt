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

import platform.test.motion.experimental.assertions.extend.SignalScope
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.Frame
import platform.test.motion.experimental.timeseries.FrameRange
import platform.test.motion.experimental.timeseries.TimeSeries

/**
 * Scope for declaring assertions, running queries, and managing evaluation sub-windows on a
 * [TimeSeries].
 */
interface EvaluationScope {

    /** The time series under evaluation. */
    val series: TimeSeries

    /**
     * The active evaluation window.
     *
     * Queries and assertions started in this scope resolve against this window.
     */
    val window: FrameRange

    /**
     * Runs [block] as an isolated sub-evaluation scope.
     *
     * If an eager query fails inside [block], only this sub-scope is aborted, allowing sibling
     * assertions and scopes to continue.
     *
     * @param description contextual label identifying this evaluation scope
     * @param block sub-evaluation logic to execute
     */
    fun evaluate(description: String, block: EvaluationScope.() -> Unit)

    /**
     * Runs [block] on a child scope narrowed to [range].
     *
     * @param range target frame window, must be contained within [window]
     * @param description optional contextual label identifying this narrowed scope
     * @param block sub-evaluation logic to execute
     * @throws IllegalArgumentException if [range] escapes the current [window]
     */
    fun within(range: FrameRange, description: String? = null, block: EvaluationScope.() -> Unit)

    /**
     * Starts a soft expectation on [signal], evaluated over [window].
     *
     * @param signal target signal to evaluate
     * @return expectation builder for defining verification rules
     */
    fun <T> expect(signal: Signal<T>): SignalExpectation<T>

    /**
     * Starts an eager query on [signal], evaluated over [window].
     *
     * @param signal target signal to query
     * @return query builder for resolving frames and aggregate values
     */
    fun <T> on(signal: Signal<T>): SignalQuery<T>
}

/**
 * Returns the feature identified by [key] as a [Signal].
 *
 * @param key feature key to extract
 * @return signal streaming sampled values of [key]
 */
fun <T> EvaluationScope.signal(key: FeatureKey<T>): Signal<T> {
    val dataPoints = series.dataPoints(key)
    return SignalScope(series, key.name, key.type) { dataPoints[it] }
}

/** First frame of the active evaluation window. */
val EvaluationScope.firstFrame: Frame
    get() = window.firstFrame

/** Last frame of the active evaluation window. */
val EvaluationScope.lastFrame: Frame
    get() = window.lastFrame

/**
 * Returns the [Frame] at 0-based [index] relative to the start of the active evaluation [window].
 *
 * @param index 0-based offset from [firstFrame]
 * @return the frame at the specified index within the current window
 */
operator fun EvaluationScope.get(index: Int): Frame = window[index]

/**
 * Runs [block] on a child scope narrowed from [frame] to the end of the window.
 *
 * @param frame start frame of the narrowed window
 * @param description optional contextual label identifying this narrowed scope
 * @param block sub-evaluation logic to execute
 */
fun EvaluationScope.after(
    frame: Frame,
    description: String? = null,
    block: EvaluationScope.() -> Unit,
) = within(frame..window.endInclusive, description, block)

/**
 * Runs [block] on a child scope narrowed from the start of the window up to [frame].
 *
 * @param frame end frame of the narrowed window
 * @param description optional contextual label identifying this narrowed scope
 * @param block sub-evaluation logic to execute
 */
fun EvaluationScope.before(
    frame: Frame,
    description: String? = null,
    block: EvaluationScope.() -> Unit,
) = within(window.start..frame, description, block)
