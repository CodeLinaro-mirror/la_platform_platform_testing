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

package android.tools.flicker.rules

import android.app.Instrumentation
import android.platform.test.rule.TestWatcher
import android.tools.FLICKER_TAG
import android.tools.flicker.FlickerBuilder
import android.tools.flicker.FlickerTestData
import android.tools.flicker.Utils.ALL_MONITORS
import android.tools.flicker.assertions.ArtifactAssertionRunner
import android.tools.flicker.assertions.AssertionData
import android.tools.flicker.assertions.AssertionFactory
import android.tools.flicker.assertions.AssertionRunner
import android.tools.flicker.assertions.FlickerChecker
import android.tools.flicker.runner.SetupTeardownRule
import android.tools.flicker.runner.TraceMonitorRule
import android.tools.flicker.runner.TransitionExecutionRule
import android.tools.flicker.runner.TransitionRunnerImpl
import android.tools.flicker.subject.events.FocusEventSubject
import android.tools.flicker.subject.layers.LayerTraceEntrySubject
import android.tools.flicker.subject.layers.LayersTraceSubject
import android.tools.flicker.subject.region.RegionTraceSubject
import android.tools.flicker.subject.wm.WindowManagerStateSubject
import android.tools.flicker.subject.wm.WindowManagerTraceSubject
import android.tools.io.Reader
import android.tools.traces.getDefaultFlickerOutputDir
import android.tools.traces.io.IResultData
import android.tools.traces.io.ResultReader
import android.tools.traces.io.ResultWriter
import android.tools.traces.monitors.ITransitionMonitor
import android.tools.withTracing
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.rules.TestRule
import org.junit.runner.Description

class FlickerTestRule(
    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation(),
    private val outputDir: File = getDefaultFlickerOutputDir(),
    private val traceMonitors: List<ITransitionMonitor> = ALL_MONITORS,
    private val flickerBuilderProvider: () -> FlickerBuilder = {
        FlickerBuilder(instrumentation, outputDir, traceMonitors = traceMonitors.toMutableList())
    },
    private val setupRules: List<TestRule> = emptyList(),
    private val resultReaderProvider: (IResultData) -> Reader = { ResultReader(it) },
    private val assertionRunnerProvider: (IResultData) -> AssertionRunner = {
        val reader = resultReaderProvider(it)
        ArtifactAssertionRunner(it, reader)
    },
    private val assertionFactory: AssertionFactory = AssertionFactory(),
    private var transition: FlickerTestData.() -> Unit,
) : TestWatcher(), FlickerChecker {
    private var result: IResultData? = null

    fun transition(command: FlickerTestData.() -> Unit): FlickerTestRule = apply {
        transition = command
    }

    private fun doProcess(assertion: AssertionData) {
        val result = result
        requireNotNull(result) { "Result shouldn't be empty" }
        val runner = assertionRunnerProvider(result)
        runner.runAssertion(assertion)?.let { throw it }
    }

    override fun starting(description: Description) {
        withTracing("FlickerTestRule#starting") {
            val localResult = result
            if (localResult == null) {
                Log.v(FLICKER_TAG, "Test not executed yet, executing")
                val testIdentifier = description.className
                val flickerTestData = flickerBuilderProvider().transitions(transition).build()
                val resultWriter =
                    ResultWriter().withName(testIdentifier).withOutputDir(flickerTestData.outputDir)
                val runner = TransitionRunnerImpl(resultWriter)

                val rules =
                    setupRules +
                        listOf(
                            TraceMonitorRule(
                                flickerTestData.traceMonitors,
                                testIdentifier,
                                flickerTestData.wmHelper,
                                resultWriter,
                            ),
                            *flickerTestData.rules.toTypedArray(),
                            SetupTeardownRule(flickerTestData, resultWriter, testIdentifier),
                            TransitionExecutionRule(flickerTestData, resultWriter, testIdentifier),
                        )
                result = runner.execute(rules, description)
            }
            result?.executionError?.let { throw it }
        }
    }

    override fun assertWmStart(assertion: WindowManagerStateSubject.() -> Unit) {
        withTracing("assertWmStart") {
            val assertionData = assertionFactory.createWmStartAssertion(assertion)
            doProcess(assertionData)
        }
    }

    override fun assertWmEnd(assertion: WindowManagerStateSubject.() -> Unit) {
        withTracing("assertWmEnd") {
            val assertionData = assertionFactory.createWmEndAssertion(assertion)
            doProcess(assertionData)
        }
    }

    override fun assertWm(assertion: WindowManagerTraceSubject.() -> Unit) {
        withTracing("assertWm") {
            val assertionData = assertionFactory.createWmAssertion(assertion)
            doProcess(assertionData)
        }
    }

    override fun assertWmTag(tag: String, assertion: WindowManagerStateSubject.() -> Unit) {
        withTracing("assertWmTag") {
            val assertionData = assertionFactory.createWmTagAssertion(tag, assertion)
            doProcess(assertionData)
        }
    }

    override fun assertWmVisibleRegion(
        componentMatcher: android.tools.traces.component.IWindowMatcher,
        assertion: RegionTraceSubject.() -> Unit,
    ) {
        withTracing("assertWmVisibleRegion") {
            val assertionData =
                assertionFactory.createWmVisibleRegionAssertion(componentMatcher, assertion)
            doProcess(assertionData)
        }
    }

    override fun assertLayersStart(assertion: LayerTraceEntrySubject.() -> Unit) {
        withTracing("assertLayersStart") {
            val assertionData = assertionFactory.createLayersStartAssertion(assertion)
            doProcess(assertionData)
        }
    }

    override fun assertLayersEnd(assertion: LayerTraceEntrySubject.() -> Unit) {
        withTracing("assertLayersEnd") {
            val assertionData = assertionFactory.createLayersEndAssertion(assertion)
            doProcess(assertionData)
        }
    }

    override fun assertLayers(assertion: LayersTraceSubject.() -> Unit) {
        withTracing("assertLayers") {
            val assertionData = assertionFactory.createLayersAssertion(assertion)
            doProcess(assertionData)
        }
    }

    override fun assertLayersTag(tag: String, assertion: LayerTraceEntrySubject.() -> Unit) {
        withTracing("assertLayersTag") {
            val assertionData = assertionFactory.createLayersTagAssertion(tag, assertion)
            doProcess(assertionData)
        }
    }

    override fun assertLayersVisibleRegion(
        componentMatcher: android.tools.traces.component.ILayerMatcher,
        useCompositionEngineRegionOnly: Boolean,
        assertion: RegionTraceSubject.() -> Unit,
    ) {
        withTracing("assertLayersVisibleRegion") {
            val assertionData =
                assertionFactory.createLayersVisibleRegionAssertion(
                    componentMatcher,
                    useCompositionEngineRegionOnly,
                    assertion,
                )
            doProcess(assertionData)
        }
    }

    override fun assertFocus(assertion: FocusEventSubject.() -> Unit) {
        withTracing("assertFocus") {
            val assertionData = assertionFactory.createFocusAssertion(assertion)
            doProcess(assertionData)
        }
    }
}
