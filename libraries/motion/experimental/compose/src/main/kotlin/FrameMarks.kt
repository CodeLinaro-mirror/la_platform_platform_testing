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

package platform.test.motion.experimental.compose

import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.Frame
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.requireValue

/** Contains standard feature keys for frame metadata. */
object FrameMarks {
    /**
     * Standard [FeatureKey] recording landmark string tags (e.g. `"touch-down"`,
     * `"animation-start"`) associated with individual frames in a [TimeSeries].
     */
    val Key: FeatureKey<List<String>> = FeatureKey("FrameMarks")
}

fun TimeSeries.markedFrames(name: String): List<Frame> {
    val column = dataPoints(FrameMarks.Key)
    return column
        .mapIndexedNotNull { index, dataPoint ->
            if (dataPoint.requireValue().contains(name)) Frame(this, index) else null
        }
        .toList()
}

fun TimeSeries.firstMarkedFrame(name: String): Frame? {
    val column = dataPoints(FrameMarks.Key)
    val index = column.indexOfFirst { dataPoint -> dataPoint.requireValue().contains(name) }

    return if (index >= 0) Frame(this, index) else null
}
