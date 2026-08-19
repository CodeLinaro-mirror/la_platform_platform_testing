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

import android.os.Build
import java.io.File
import java.io.InputStream
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.comparison.Comparison
import platform.test.motion.experimental.assertions.extend.EvaluationExtensionScope
import platform.test.motion.experimental.assertions.golden.GoldenScope
import platform.test.motion.experimental.assertions.golden.impl.GoldenImplementation.GOLDEN_EXTENSION
import platform.test.motion.experimental.assertions.golden.impl.GoldenImplementation.GOLDEN_IDENTIFIER_REGEX
import platform.test.motion.experimental.proto.CheckResult
import platform.test.motion.experimental.proto.MotionGolden
import platform.test.motion.experimental.timeseries.DataPoint
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.persistence.toProto
import platform.test.motion.experimental.timeseries.persistence.toTimeSeries
import platform.test.screenshot.GoldenPathManager

internal data class GoldenSignalEntry<T>(val signal: Signal<T>, val comparison: Comparison<T>)

internal class GoldenScopeImpl : GoldenScope {
    val entries = mutableListOf<GoldenSignalEntry<*>>()

    override fun <T> include(signal: Signal<T>, comparison: Comparison<T>) {
        entries.add(GoldenSignalEntry(signal, comparison))
    }
}

fun EvaluationExtensionScope.evaluateGoldenImpl(
    goldenPathManager: GoldenPathManager,
    name: String? = null,
    spec: GoldenScope.() -> Unit,
) {
    val goldenName = name ?: identity.name.ifEmpty { "golden" }
    require(goldenName.matches(GOLDEN_IDENTIFIER_REGEX)) {
        "Golden identifier '$goldenName' does not satisfy the naming requirement. " +
            "Allowed characters are: '[A-Za-z0-9_.-]'"
    }

    fun createGoldenTimeSeries(goldenEntries: List<GoldenSignalEntry<*>>): TimeSeries {
        // 1. Build actual TimeSeries over the ambient window
        val currentFrames = window.frames
        val frameTimes = currentFrames.map { series.frameTimes[it.index] }
        val featureMap = mutableMapOf<FeatureKey<*>, List<DataPoint<*>>>()

        goldenEntries.forEach { entry ->
            context.registerSignal(entry.signal)
            val key = FeatureKey<Any?>(entry.signal.label, entry.signal.type)
            val dataPoints = currentFrames.map { frame -> entry.signal[frame] }
            featureMap[key] = dataPoints
        }

        return TimeSeries(frameTimes, featureMap)
    }

    val assetsPath = goldenPathManager.assetsPathRelativeToBuildRoot
    val goldenRelativePath =
        goldenPathManager.goldenIdentifierResolver(goldenName, GOLDEN_EXTENSION)

    val goldenEntries = GoldenScopeImpl().apply(spec).entries
    val actualTimeSeries = createGoldenTimeSeries(goldenEntries)

    val expectedGolden =
        runCatching {
                val goldenInputStream =
                    openReferenceGoldenStream(goldenPathManager, goldenRelativePath)
                goldenInputStream?.use { MotionGolden.parseFrom(it) }
            }
            .getOrNull()
    val expectedTimeSeries = expectedGolden?.series?.toTimeSeries(registry)

    val comparisonFacts = expectedTimeSeries?.let {
        compareTimeSeries(
            actualTimeSeries = actualTimeSeries,
            expectedTimeSeries = it,
            entries = goldenEntries,
            windowStartIndex = window.start.index,
        )
    }

    val goldenBuilder =
        CheckResult.Golden.newBuilder().apply {
            actual = MotionGolden.newBuilder().setSeries(actualTimeSeries.toProto(registry)).build()
            goldenRepoPath = "$assetsPath/$goldenRelativePath"
            goldenIdentifier = goldenName
            if (expectedGolden != null) {
                reference = expectedGolden
            }
        }

    val description = "matches golden '$goldenName'"
    val fullDescription =
        if (context.path.isNotEmpty()) "${context.path.joinToString(" -> ")} -> $description"
        else description

    val goldenCheckResult =
        CheckResult.newBuilder()
            .apply {
                this.description = fullDescription
                windowStartIndex = window.start.index
                windowEndIndex = window.endInclusive.index
                golden = goldenBuilder.build()
                if (comparisonFacts != null) {
                    verdict =
                        if (comparisonFacts.isEmpty()) CheckResult.Verdict.PASSED
                        else CheckResult.Verdict.FAILED
                    addAllFacts(comparisonFacts)
                } else {
                    verdict = CheckResult.Verdict.MISSING_REFERENCE
                    addFacts(
                        CheckResult.Fact.newBuilder()
                            .setDetail("Golden file [$goldenRelativePath] not found")
                    )
                }
            }
            .build()

    context.recordCheck(goldenCheckResult)
}

/**
 * Opens the reference golden [InputStream] for [goldenRelativePath], explicitly distinguishing
 * between on-device test execution and host deviceless/Robolectric test execution.
 *
 * - On physical devices and emulators (`!Build.FINGERPRINT.contains("robolectric")`), golden
 *   reference assets are packaged directly into Android assets within the APK.
 * - In Robolectric host unit tests (`Build.FINGERPRINT.contains("robolectric")`), golden reference
 *   files are read from the repository filesystem:
 *     - Under Gradle/Sonata (`ANDROID_BUILD_TOP` is set), the test runner working directory is in a
 *       subproject build directory (`/out/gradle/sonata/projects/...`), so paths are resolved
 *       relative to `ANDROID_BUILD_TOP`.
 *     - Under Soong/atest, the test runner working directory is the repository root
 *       (`$ANDROID_BUILD_TOP`), so paths are resolved directly.
 */
private fun openReferenceGoldenStream(
    goldenPathManager: GoldenPathManager,
    goldenRelativePath: String,
): InputStream? {
    val isRobolectric = Build.FINGERPRINT.contains("robolectric")
    if (!isRobolectric) {
        // On physical devices / emulators, read exclusively from packaged Android assets.
        return runCatching { goldenPathManager.appContext.assets.open(goldenRelativePath) }
            .getOrNull()
    }

    // In Robolectric host tests, read from the local repository filesystem.
    val assetsPath = goldenPathManager.assetsPathRelativeToBuildRoot
    val buildTop = System.getenv("ANDROID_BUILD_TOP")
    val file =
        if (buildTop != null) {
            File(File(buildTop, assetsPath), goldenRelativePath)
        } else {
            File(assetsPath, goldenRelativePath)
        }

    return if (file.exists()) file.inputStream() else null
}

internal object GoldenImplementation {

    /** File extension for binary protobuf golden reference files. */
    const val GOLDEN_EXTENSION = "motion.binpb"

    val GOLDEN_IDENTIFIER_REGEX = "^[A-Za-z0-9_\\-\\.]+$".toRegex()
}
