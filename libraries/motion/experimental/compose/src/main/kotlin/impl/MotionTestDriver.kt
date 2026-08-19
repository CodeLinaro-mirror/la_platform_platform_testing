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

package platform.test.motion.experimental.compose.impl

import android.os.Looper
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.MainTestClock
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.core.os.HandlerCompat
import java.util.concurrent.FutureTask

/**
 * Invoker interface for executing actions synchronously on the main UI thread without implicit
 * waits.
 */
internal interface UiThreadInvoker {
    /**
     * Executes [block] on the UI thread inside a `runWithoutImplicitWait` scope.
     *
     * @param block code block to execute on the UI thread
     * @return result produced by [block]
     */
    operator fun <T> invoke(block: () -> T): T
}

/**
 * Bridge abstracting differences between [ComposeTestRule] and [ComposeUiTest] environments.
 *
 * @property nodeProvider semantics node interactions provider for fetching UI nodes
 * @property invokeOnUiThread executor running blocks on the main thread via
 *   `runWithoutImplicitWait`
 * @property mainClock test clock controlling virtual time progression
 * @property hasPendingWork evaluator checking whether Compose has pending animations or
 *   recompositions
 * @property waitForIdle callback waiting for the Compose test environment to become idle
 */
internal class MotionTestDriver(
    val nodeProvider: SemanticsNodeInteractionsProvider,
    val invokeOnUiThread: UiThreadInvoker,
    val mainClock: MainTestClock,
    val hasPendingWork: () -> Boolean,
    val waitForIdle: () -> Unit,
) : SemanticsNodeInteractionsProvider by nodeProvider {
    companion object {
        /** The duration of a frame in a compose test. Always 16ms. */
        const val FRAME_DURATION_MILLIS = 16L
    }
}

/**
 * Creates a [MotionTestDriver] backed by this [ComposeTestRule].
 *
 * @return new [MotionTestDriver] bound to the test rule
 */
internal fun ComposeTestRule.createTestRuleMotionTestDriver(): MotionTestDriver {
    return MotionTestDriver(
        nodeProvider = this,
        invokeOnUiThread =
            DelegatingUiThreadInvoker(
                object : ImplicitWaitRunner {
                    override fun <T> run(block: () -> T): T = runWithoutImplicitWait(block)
                }
            ),
        mainClock = mainClock,
        hasPendingWork = ::hasPendingWork,
        waitForIdle = ::waitForIdle,
    )
}

/**
 * Creates a [MotionTestDriver] backed by this [ComposeUiTest].
 *
 * @return new [MotionTestDriver] bound to the test environment
 */
internal fun ComposeUiTest.createUiTestMotionTestDriver(): MotionTestDriver {
    return MotionTestDriver(
        nodeProvider = this,
        invokeOnUiThread =
            DelegatingUiThreadInvoker(
                object : ImplicitWaitRunner {
                    override fun <T> run(block: () -> T): T = runWithoutImplicitWait(block)
                }
            ),
        mainClock = mainClock,
        hasPendingWork = ::hasPendingWork,
        waitForIdle = ::waitForIdle,
    )
}

private interface ImplicitWaitRunner {
    fun <T> run(block: () -> T): T
}

private class DelegatingUiThreadInvoker(private val runner: ImplicitWaitRunner) : UiThreadInvoker {

    private val asyncMainHandler = HandlerCompat.createAsync(Looper.getMainLooper())

    override fun <T> invoke(block: () -> T): T {
        return if (Looper.myLooper() === Looper.getMainLooper()) {
            runner.run(block)
        } else {
            FutureTask({ runner.run(block) }).also { asyncMainHandler.post(it) }.get()
        }
    }
}
