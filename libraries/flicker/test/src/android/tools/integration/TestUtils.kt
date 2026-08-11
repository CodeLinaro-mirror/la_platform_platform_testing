/*
 * Copyright (C) 2023 The Android Open Source Project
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

import android.annotation.SuppressLint
import android.app.Instrumentation
import android.tools.device.apphelpers.BrowserAppHelper
import android.tools.device.apphelpers.MessagingAppHelper
import android.tools.flicker.FlickerBuilder
import android.tools.flicker.datastore.CachedResultWriter
import android.tools.flicker.datastore.DataStore
import android.tools.flicker.runner.SetupTeardownRule
import android.tools.flicker.runner.TransitionExecutionRule
import android.tools.flicker.runner.TransitionRunnerImpl
import android.tools.testutils.TEST_SCENARIO
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.Description

@SuppressLint("VisibleForTests")
object TestUtils {
    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    internal const val TAG = "tag"
    internal const val FAILURE = "Expected failure"
    internal val setupAndTearDownTestApp = BrowserAppHelper(instrumentation)
    internal val transitionTestApp = MessagingAppHelper(instrumentation)

    private fun createFlicker(onExecuted: () -> Unit) =
        FlickerBuilder(instrumentation)
            .apply {
                setup {
                    // Shouldn't be in the trace we run assertions on
                    setupAndTearDownTestApp.launchViaIntent(wmHelper)
                    setupAndTearDownTestApp.exit(wmHelper)
                }
                transitions {
                    // Should be in the trace we run assertions on
                    transitionTestApp.launchViaIntent(wmHelper)
                    createTag(TAG)
                    onExecuted()
                }
                teardown {
                    // Shouldn't be in the trace we run assertions on
                    setupAndTearDownTestApp.launchViaIntent(wmHelper)
                    setupAndTearDownTestApp.exit(wmHelper)
                }
            }
            .build()

    fun runTransition(onExecuted: () -> Unit) {
        DataStore.clear()
        val flicker = createFlicker(onExecuted)

        val writer = CachedResultWriter().withName(TEST_SCENARIO.key).withOutputDir(flicker.outputDir)
        val runner = TransitionRunnerImpl(resultWriter = writer)
        val rules =
            listOf(
                android.tools.flicker.runner.TraceMonitorRule(flicker.traceMonitors, TEST_SCENARIO.key, flicker.wmHelper, writer),
                *flicker.rules.toTypedArray(),
                SetupTeardownRule(flicker, writer, TEST_SCENARIO.key),
                TransitionExecutionRule(flicker, writer, TEST_SCENARIO.key),
            )
        runner.execute(rules, Description.createTestDescription(this::class.java, "test"))
    }
}
