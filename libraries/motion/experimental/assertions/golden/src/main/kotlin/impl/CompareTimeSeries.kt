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

package platform.test.motion.experimental.assertions.golden.impl

import kotlin.collections.forEach
import platform.test.motion.experimental.assertions.comparison.Comparison
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.isPresent
import platform.test.motion.experimental.timeseries.requireValue

internal fun compareTimeSeries(
    actualTimeSeries: TimeSeries,
    expectedTimeSeries: TimeSeries,
    entries: List<GoldenSignalEntry<*>>,
    windowStartIndex: Int,
): List<CheckResult.Fact> {
    val facts = mutableListOf<CheckResult.Fact>()

    // Frame count check
    if (actualTimeSeries.frameCount != expectedTimeSeries.frameCount) {
        facts.add(
            CheckResult.Fact.newBuilder()
                .setDetail(
                    "Frame count mismatch: expected ${expectedTimeSeries.frameCount} frames, " +
                        "but was ${actualTimeSeries.frameCount}"
                )
                .build()
        )
    }

    val minFrameCount = minOf(actualTimeSeries.frameCount, expectedTimeSeries.frameCount)

    // Feature checks
    val actualKeysByName = actualTimeSeries.keys.associateBy { it.name }
    val expectedKeysByName = expectedTimeSeries.keys.associateBy { it.name }

    entries.forEach { entry ->
        val featureName = entry.signal.label
        val expectedKey = expectedKeysByName[featureName]
        if (expectedKey == null) {
            facts.add(
                CheckResult.Fact.newBuilder()
                    .setDetail("Feature '$featureName' is missing in golden reference")
                    .build()
            )
            return@forEach
        }

        val actualKey = actualKeysByName[featureName] ?: return@forEach
        val actualDataPoints = actualTimeSeries.dataPoints(actualKey)
        val expectedDataPoints = expectedTimeSeries.dataPoints(expectedKey)

        @Suppress("UNCHECKED_CAST") val comparison = entry.comparison as Comparison<Any?>

        for (i in 0 until minFrameCount) {
            val actualDp = actualDataPoints[i]
            val expectedDp = expectedDataPoints[i]
            val globalFrameIndex = windowStartIndex + i

            if (actualDp.isPresent() != expectedDp.isPresent()) {
                val actualStr =
                    if (actualDp.isPresent()) "present (${actualDp.requireValue()})" else "absent"
                val expectedStr =
                    if (expectedDp.isPresent()) "present (${expectedDp.requireValue()})"
                    else "absent"
                facts.add(
                    CheckResult.Fact.newBuilder()
                        .setFrameIndex(globalFrameIndex)
                        .setDetail(
                            "feature '$featureName' presence mismatch: actual was $actualStr, expected was $expectedStr"
                        )
                        .build()
                )
            } else if (actualDp.isPresent()) {
                val actualVal = actualDp.requireValue()
                val expectedVal = expectedDp.requireValue()
                if (!comparison.compare(actualVal, expectedVal)) {
                    facts.add(
                        CheckResult.Fact.newBuilder()
                            .setFrameIndex(globalFrameIndex)
                            .setDetail(
                                "feature '$featureName': ${comparison.describe(actualVal, expectedVal)}"
                            )
                            .build()
                    )
                }
            }
        }
    }

    // Check for extra features in golden that were not included
    val includedNames = entries.map { it.signal.label }.toSet()
    expectedTimeSeries.keys.forEach { expectedKey ->
        if (expectedKey.name !in includedNames) {
            facts.add(
                CheckResult.Fact.newBuilder()
                    .setDetail("Golden reference contains extra feature '${expectedKey.name}'")
                    .build()
            )
        }
    }

    return facts
}
