/*
 * Copyright (C) 2024 The Android Open Source Project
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

package android.tools.io

import android.annotation.SuppressLint
import android.tools.Timestamps
import android.tools.testutils.CleanFlickerEnvironmentRule
import android.tools.testutils.TEST_SCENARIO_KEY
import android.tools.testutils.TestTraces
import android.tools.testutils.assertExceptionMessage
import android.tools.testutils.assertThrows
import android.tools.testutils.newTestResultWriter
import android.tools.testutils.outputFileName
import android.tools.traces.deleteIfExists
import android.tools.traces.io.ResultReader
import android.tools.traces.io.ResultWriter
import com.google.common.truth.Truth
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.ClassRule
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** Tests for [ResultWriter] */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@SuppressLint("VisibleForTests")
class ResultWriterTest {

    @Test
    fun cannotWriteFileWithoutScenario() {
        val exception =
            assertThrows<IllegalArgumentException> {
                newTestResultWriter(testIdentifier = "").write()
            }

        assertExceptionMessage(exception, "Test identifier shouldn't be empty")
    }

    @Test
    fun writesEmptyFile() {
        outputFileName(RunStatus.RUN_EXECUTED).deleteIfExists()
        val writer = newTestResultWriter()
        val result = writer.write()
        Truth.assertThat(result.artifacts).hasLength(0)
        Truth.assertWithMessage("Transition start time")
            .that(result.transitionTimeRange.start)
            .isEqualTo(Timestamps.min())
        Truth.assertWithMessage("Transition end time")
            .that(result.transitionTimeRange.end)
            .isEqualTo(Timestamps.max())
        val reader = ResultReader(result)
        Truth.assertWithMessage("File count").that(reader.countFiles()).isEqualTo(0)
    }

    @Test
    fun writesUndefinedFile() {
        outputFileName(RunStatus.RUN_EXECUTED).deleteIfExists()
        val writer =
            ResultWriter()
                .withName(TEST_SCENARIO_KEY)
                .withOutputDir(createTempDirectory().toFile())
                .addTraceResult(TraceType.WM, File.createTempFile("test", ""))
        val result = writer.write()
        Truth.assertThat(result.artifacts).hasLength(1)
        val path = File(result.artifacts.first().absolutePath)
        validateFileName(path, RunStatus.UNDEFINED)
    }

    @Test
    fun writesRunCompleteFile() {
        outputFileName(RunStatus.RUN_EXECUTED).deleteIfExists()
        val writer =
            newTestResultWriter()
                .addTraceResult(TraceType.WM, File.createTempFile("test", ""))
                .setRunComplete()
        val result = writer.write()
        Truth.assertThat(result.artifacts).hasLength(1)
        val path = File(result.artifacts.first().absolutePath)
        validateFileName(path, RunStatus.RUN_EXECUTED)
    }

    @Test
    fun writesRunFailureFile() {
        outputFileName(RunStatus.RUN_FAILED).deleteIfExists()
        val writer =
            newTestResultWriter()
                .addTraceResult(TraceType.WM, File.createTempFile("test", ""))
                .setRunFailed(EXPECTED_FAILURE)
        val result = writer.write()
        Truth.assertThat(result.artifacts).hasLength(1)
        val path = File(result.artifacts.first().absolutePath)
        validateFileName(path, RunStatus.RUN_FAILED)
        Truth.assertWithMessage("Expected assertion")
            .that(result.executionError)
            .isEqualTo(EXPECTED_FAILURE)
    }

    @Test
    fun writesTransitionTime() {
        val writer =
            newTestResultWriter()
                .addTraceResult(TraceType.WM, File.createTempFile("test", ""))
                .setTransitionStartTime(TestTraces.TIME_5)
                .setTransitionEndTime(TestTraces.TIME_10)

        val result = writer.write()
        Truth.assertWithMessage("Transition start time")
            .that(result.transitionTimeRange.start)
            .isEqualTo(TestTraces.TIME_5)
        Truth.assertWithMessage("Transition end time")
            .that(result.transitionTimeRange.end)
            .isEqualTo(TestTraces.TIME_10)
    }

    @Test
    fun writeWMTrace() {
        val writer =
            newTestResultWriter().addTraceResult(TraceType.WM, TestTraces.LegacyWMTrace.FILE)
        val result = writer.write()
        val reader = ResultReader(result)
        Truth.assertWithMessage("File count").that(reader.countFiles()).isEqualTo(1)
        Truth.assertWithMessage("Has file with type")
            .that(reader.hasTraceFile(TraceType.WM))
            .isTrue()
    }

    @Test
    fun writeLayersTrace() {
        val writer =
            newTestResultWriter().addTraceResult(TraceType.PERFETTO, TestTraces.LayerTrace.FILE)
        val result = writer.write()
        val reader = ResultReader(result)
        Truth.assertWithMessage("File count").that(reader.countFiles()).isEqualTo(1)
        Truth.assertWithMessage("Has file with type")
            .that(reader.hasTraceFile(TraceType.PERFETTO))
            .isTrue()
    }

    @Test
    fun writeTransactionTrace() {
        val writer =
            newTestResultWriter()
                .addTraceResult(TraceType.PERFETTO, TestTraces.TransactionTrace.FILE)
        val result = writer.write()
        val reader = ResultReader(result)
        Truth.assertWithMessage("File count").that(reader.countFiles()).isEqualTo(1)
        Truth.assertWithMessage("Has file with type")
            .that(reader.hasTraceFile(TraceType.PERFETTO))
            .isTrue()
    }

    @Test
    fun writeAllTraces() {
        val writer =
            newTestResultWriter()
                .addTraceResult(TraceType.WM, TestTraces.LegacyWMTrace.FILE)
                .addTraceResult(TraceType.PERFETTO, TestTraces.LayerTrace.FILE)
        val result = writer.write()
        val reader = ResultReader(result)
        Truth.assertWithMessage("File count").that(reader.countFiles()).isEqualTo(2)
        Truth.assertWithMessage("Has file with type")
            .that(reader.hasTraceFile(TraceType.WM))
            .isTrue()
        Truth.assertWithMessage("Has file with type")
            .that(reader.hasTraceFile(TraceType.PERFETTO))
            .isTrue()
    }

    @Test
    fun writesScreenRecordingSeparately() {
        val writer =
            newTestResultWriter()
                .addTraceResult(TraceType.SCREEN_RECORDING, TestTraces.ScreenRecording.FILE)
                .addTraceResult(TraceType.PERFETTO, TestTraces.TransactionTrace.FILE)

        val result = writer.write()

        Truth.assertThat(result.artifacts).hasLength(2)

        val screenRecordingArtifact =
            result.artifacts.firstOrNull {
                it.hasTrace(ResultArtifactDescriptor(TraceType.SCREEN_RECORDING))
            }
        val otherTraceArtifact =
            result.artifacts.firstOrNull {
                it.hasTrace(ResultArtifactDescriptor(TraceType.PERFETTO))
            }

        Truth.assertWithMessage("Screen recording artifact exists")
            .that(screenRecordingArtifact)
            .isNotNull()
        Truth.assertWithMessage("Other trace artifact exists").that(otherTraceArtifact).isNotNull()

        Truth.assertWithMessage("Screen recording artifact contains only screen recording")
            .that(screenRecordingArtifact?.traceCount())
            .isEqualTo(1)
        Truth.assertWithMessage("Other trace artifact contains only other trace")
            .that(otherTraceArtifact?.traceCount())
            .isEqualTo(1)
    }

    companion object {
        private val EXPECTED_FAILURE = IllegalArgumentException("Expected test exception")

        private fun validateFileName(filePath: File, status: RunStatus) {
            Truth.assertWithMessage("File name contains run status")
                .that(filePath.name)
                .contains(status.prefix)
        }

        @ClassRule @JvmField val ENV_CLEANUP = CleanFlickerEnvironmentRule()
    }
}
