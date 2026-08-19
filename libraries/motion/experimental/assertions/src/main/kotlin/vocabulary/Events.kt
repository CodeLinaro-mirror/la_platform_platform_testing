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

package platform.test.motion.experimental.assertions.vocabulary

import platform.test.motion.experimental.assertions.SignalQuery
import platform.test.motion.experimental.assertions.extend.defineQuery
import platform.test.motion.experimental.assertions.extend.value
import platform.test.motion.experimental.timeseries.Frame

/**
 * Returns the first frame in the evaluation window where [matches] is true.
 *
 * @param description contextual label describing the query condition
 * @param matches predicate to match against sample values
 * @return first matching [Frame]
 */
fun <T> SignalQuery<T>.first(description: String = "first frame", matches: (T) -> Boolean): Frame =
    defineQuery(description) {
        val sample = signalView.presentSamples().firstOrNull { matches(it.value) }
        failIfNull(sample) { "no matching frame found in window ${signalView.window}" }.frame
    }

/**
 * Returns the last frame in the evaluation window where [matches] is true.
 *
 * @param description contextual label describing the query condition
 * @param matches predicate to match against sample values
 * @return last matching [Frame]
 */
fun <T> SignalQuery<T>.last(description: String = "last frame", matches: (T) -> Boolean): Frame =
    defineQuery(description) {
        val sample = signalView.presentSamples().lastOrNull { matches(it.value) }
        failIfNull(sample) { "no matching frame found in window ${signalView.window}" }.frame
    }
