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

import platform.test.motion.experimental.timeseries.Frame

/** Entry-point to declare assertions on a [Signal] over a time window. */
interface SignalExpectation<T> {

    /**
     * Narrows the expectation to evaluate only over present samples, skipping absent frames.
     *
     * @return a new [SignalExpectation] that ignores absent frames
     */
    fun wherePresent(): SignalExpectation<T>

    /**
     * Narrows the expectation to evaluate against a single [frame].
     *
     * @param frame target frame to evaluate
     * @return a single-sample expectation builder
     */
    fun at(frame: Frame): SampleExpectation<T>
}

/** Entry-point to declare assertions on a single sample of a [Signal]. */
interface SampleExpectation<T>
