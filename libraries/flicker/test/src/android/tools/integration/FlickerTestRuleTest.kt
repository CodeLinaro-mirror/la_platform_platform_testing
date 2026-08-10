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

package android.tools.integration

import android.tools.flicker.assertions.AssertionData
import android.tools.flicker.assertions.AssertionDataImpl
import android.tools.flicker.assertions.AssertionFactory
import android.tools.flicker.assertions.AssertionRunner
import android.tools.flicker.assertions.SubjectsParser
import android.tools.flicker.FlickerTestData
import android.tools.flicker.rules.FlickerTestRule
import android.tools.flicker.subject.layers.LayersTraceSubject
import android.tools.traces.monitors.TraceMonitor
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth
import org.junit.ClassRule
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class FlickerTestRuleTest {
    private val localAssertionRunner = TestAssertionRunner()
    private val localTraceMonitor = mock<TraceMonitor>()

    @get:Rule
    val localRule =
        makeFlickerRule(
            assertionRunner = localAssertionRunner,
            traceMonitors = listOf(localTraceMonitor),
        ) {
            localCounter++
        }

    @Test
    fun transitionRunsTestAndClassRuleTest() {
        assert(classCounter == 1) { "Class counter should be 1" }
        assert(localCounter == 1) { "Local counter should be 1" }
        assertMonitorExecutedAndStopped()
    }

    @Test
    fun transitionRunsTestAndClassRuleClassTest() {
        assert(classCounter == 1) { "Class counter should be 1" }
        assert(localCounter == 2) { "Local counter should be 2" }
        assertMonitorExecutedAndStopped()
    }

    @Test
    fun classRuleExecutedTest() {
        var executed = false
        classRule.assertLayers { executed = true }
        assert(executed) { "Assertion was not executed" }
        assert(classAssertionRunner.counter == 1) { "Assertion counter should be 1" }
        assertMonitorExecutedAndStopped()
    }

    @Test
    fun testRuleExecutedTest() {
        var executed = false
        localRule.assertLayers { executed = true }
        assert(executed) { "Assertion was not executed" }
        assert(localAssertionRunner.counter == 1) { "Assertion counter should be 1" }
        assertMonitorExecutedAndStopped()
    }

    @Test(expected = MyException::class)
    fun testRunsAssertionAndThrowsException() {
        localRule.assertLayers { throw MyException() }
        assertMonitorExecutedAndStopped()
    }

    @Test
    fun classAndTestRuleExecutedTwice() {
        var executionCount = 0
        localRule.assertLayers { executionCount++ }
        localRule.assertLayers { executionCount++ }
        assert(localAssertionRunner.counter == 1) { "Assertion counter should be 1" }
        Truth.assertWithMessage("Execution count").that(executionCount).isEqualTo(2)

        executionCount = 0
        classRule.assertLayers { executionCount++ }
        classRule.assertLayers { executionCount++ }
        assert(classAssertionRunner.counter == 1) { "Assertion counter should be 1" }
        Truth.assertWithMessage("Execution count").that(executionCount).isEqualTo(2)

        assertMonitorExecutedAndStopped()
    }

    private fun assertMonitorExecutedAndStopped() {
        verify(localTraceMonitor, times(1)).start()
        verify(localTraceMonitor, times(1)).stop(any())
    }

    class TestAssertionRunner(var counter: Int = 0) : AssertionRunner {
        override fun runAssertion(assertion: AssertionData): Throwable? {
            counter++
            val parser =
                mock<SubjectsParser> {
                    on { getSubjectOfType(any(), any()) } doAnswer { mock<LayersTraceSubject>() }
                }
            assertion.checkAssertion(parser)
            return null
        }
    }

    companion object {
        private var classCounter = 0
        private var localCounter = 0

        private val classAssertionRunner = TestAssertionRunner()
        private val classTraceMonitor = mock<TraceMonitor>()

        @ClassRule
        @JvmField
        val classRule =
            makeFlickerRule(
                assertionRunner = classAssertionRunner,
                traceMonitors = listOf(classTraceMonitor),
            ) {
                classCounter++
            }

        class MyException : Exception()

        private fun makeFlickerRule(
            assertionRunner: AssertionRunner,
            traceMonitors: List<TraceMonitor>,
            transition: FlickerTestData.() -> Unit,
        ) =
            FlickerTestRule(
                assertionRunnerProvider = { assertionRunner },
                assertionFactory =
                    mock<AssertionFactory> {
                        on { createLayersAssertion(any()) } doAnswer
                            {
                                AssertionDataImpl(
                                    "ALL",
                                    LayersTraceSubject::class,
                                    it.getArgument(0),
                                )
                            }
                    },
                traceMonitors = traceMonitors,
                transition = transition,
            )
    }
}
