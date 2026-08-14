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

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.FailureMetadata
import com.google.common.truth.Subject
import com.google.common.truth.Subject.Factory
import com.google.common.truth.Truth
import java.io.File
import platform.test.motion.experimental.proto.EvaluationId
import platform.test.motion.experimental.proto.EvaluationResult as ProtoEvaluationResult
import platform.test.motion.experimental.timeseries.TimeSeries
import platform.test.motion.experimental.timeseries.persistence.ValueCodecRegistry

/** Entry point for Google Truth assertions on [TimeSeries] instances. */
object Truth {
    /**
     * Creates a [TimeSeriesSubject] for asserting conditions on [timeSeries].
     *
     * @param timeSeries target time series to assert on
     * @return truth subject for [timeSeries]
     */
    fun assertThat(timeSeries: TimeSeries): TimeSeriesSubject =
        Truth.assertAbout(TimeSeries).that(timeSeries)

    /**
     * Returns a factory for [TimeSeriesSubject] instances to be used with [Truth.assertAbout].
     *
     * @return truth subject factory for time series
     */
    private val TimeSeries: Factory<TimeSeriesSubject, TimeSeries> =
        Factory { failureMetadata: FailureMetadata, subject: TimeSeries? ->
            TimeSeriesSubject(failureMetadata, subject)
        }
}

/** Truth [Subject] providing assertion methods for [TimeSeries]. */
class TimeSeriesSubject
internal constructor(failureMetadata: FailureMetadata, private val actual: TimeSeries?) :
    Subject(failureMetadata, actual) {

    /**
     * Evaluates [block] against this time series, writes the binary protobuf artifact to disk, and
     * fails the test if any assertion fails.
     *
     * For most use cases, prefer using the domain-specific `satisfies` extension functions (such as
     * those in `platform.test.motion.experimental.assertions.codecs` or
     * `platform.test.motion.experimental.compose.assertions.codecs`), which supply appropriate
     * default codec registries.
     *
     * @param identity evaluation identifier
     * @param registry codec registry for serializing time series and derived signal values
     * @param block evaluation block containing expectations and queries
     * @throws AssertionError if any expectation or query within [block] fails
     */
    fun satisfies(
        identity: EvaluationId,
        registry: ValueCodecRegistry,
        block: EvaluationScope.() -> Unit,
    ) {
        isNotNull()

        val result = checkNotNull(actual).evaluate(identity, registry, block)
        writeEvaluationResult(result.proto)
        if (!result.passed) {
            throw AssertionError(result.failureMessage)
        }
    }

    private fun writeEvaluationResult(result: ProtoEvaluationResult) {
        val dir = getEvaluationResultDirectory() ?: return
        dir.mkdirs()
        val file = File(dir, "${result.identity.uuid}.evaluation.binpb")
        file.outputStream().use { out -> result.writeTo(out) }
    }

    companion object {
        private const val TAG = "TimeSeriesSubject"

        fun getEvaluationResultDirectory(): File? {
            return if (isRobolectricRuntime()) {
                if (isGradle()) File("/tmp/motion") else null
            } else {
                runCatching { InstrumentationRegistry.getInstrumentation().context }
                    .getOrNull()
                    ?.let { File(it.filesDir, "motion") }
            }
        }

        fun isRobolectricRuntime(): Boolean {
            return runCatching { Build.FINGERPRINT.contains("robolectric") }.getOrDefault(false)
        }

        fun isGradle(): Boolean {
            return System.getProperty("java.class.path")?.contains("gradle-worker.jar") ?: false
        }
    }
}
