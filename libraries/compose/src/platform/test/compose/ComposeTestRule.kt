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

package platform.test.compose

import android.Manifest
import android.app.ActivityOptions
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresPermission
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule as AndroidComposeTestRuleV2
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Factory method to provide an implementation of ComposeContentTestRule.
 *
 * This variant disables task launch / close animation, reducing the wall-time needed to run a
 * single test. There are no functional differences compared to [createComposeRule].
 *
 * NOTE: The START_TASKS_FROM_RECENTS permission requires the test binary to be signed using the
 * respective platform certificate.
 *
 * @see androidx.compose.ui.test.junit4.v2.createComposeRule
 */
@RequiresPermission(Manifest.permission.START_TASKS_FROM_RECENTS)
fun createComposeRule():
    AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> {
    // TODO: Default this to true
    return createComposeRuleInternal(EmptyCoroutineContext, false)
}

/**
 * Factory method to provide an implementation of ComposeContentTestRule.
 *
 * This variant disables task launch / close animation, reducing the wall-time needed to run a
 * single test. There are no functional differences compared to [createComposeRule].
 *
 * NOTE: The START_TASKS_FROM_RECENTS permission requires the test binary to be signed using the
 * respective platform certificate.
 *
 * `<uses-permission android:name="android.permission.START_TASKS_FROM_RECENTS"/>`
 *
 * @param effectContext The [CoroutineContext] used to run the composition.
 * @see androidx.compose.ui.test.junit4.v2.createComposeRule
 */
@RequiresPermission(Manifest.permission.START_TASKS_FROM_RECENTS)
fun createComposeRule(
    effectContext: CoroutineContext
): AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> {
    return createComposeRuleInternal(effectContext, true)
}

/**
 * Factory method to provide an implementation of ComposeContentTestRule.
 *
 * This variant disables task launch / close animation, reducing the wall-time needed to run a
 * single test. There are no functional differences compared to [createComposeRule].
 *
 * NOTE: The START_TASKS_FROM_RECENTS permission requires the test binary to be signed using the
 * respective platform certificate.
 *
 * @param useV2ComposeTestRule Whether to use the V2 implementation of [AndroidComposeTestRule],
 *   which ensures more deterministic scheduling of coroutines using the `StandardTestDispatcher`
 * @see androidx.compose.ui.test.junit4.v2.createComposeRule
 */
@Deprecated("pass in `useV2ComposeTestRule = false` to ensure a v1 ComposeTestRule is created.")
@RequiresPermission(Manifest.permission.START_TASKS_FROM_RECENTS)
fun createComposeRule(
    useV2ComposeTestRule: Boolean
): AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> {
    return createComposeRuleInternal(EmptyCoroutineContext, useV2ComposeTestRule)
}

internal fun createComposeRuleInternal(
    effectContext: CoroutineContext,
    useV2ComposeTestRule: Boolean,
): AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> {
    val activityRule =
        ActivityScenarioRule(
            ComponentActivity::class.java,
            ActivityOptions.makeCustomTaskAnimation(
                    getInstrumentation().getContext(),
                    0,
                    0,
                    null,
                    null,
                    null,
                )
                .toBundle(),
        )

    if (useV2ComposeTestRule) {
        return AndroidComposeTestRuleV2(
            activityRule = activityRule,
            effectContext = effectContext,
            activityProvider = ::getActivityFromTestRule,
        )
    } else {

        return AndroidComposeTestRule(
            activityRule = activityRule,
            effectContext = effectContext,
            activityProvider = ::getActivityFromTestRule,
        )
    }
}

internal fun getActivityFromTestRule(
    rule: ActivityScenarioRule<ComponentActivity>
): ComponentActivity {
    var activity: ComponentActivity? = null
    rule.scenario.onActivity { activity = it }
    if (activity == null) {
        throw IllegalStateException("Activity was not set in the ActivityScenarioRule!")
    }
    return activity
}
