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

package android.platform.test.rule

import android.content.ComponentName
import android.os.Process
import android.platform.uiautomatorhelpers.WaitResult
import android.platform.uiautomatorhelpers.WaitUtils.waitToBecomeTrue
import android.util.Log
import com.google.common.truth.Truth.assertThat
import org.junit.runner.Description

/**
 * Changes the default launcher to the given component name and reverting after the test.
 *
 * The rule will result in an assertion failure if the change is unsuccessful.
 */
class ChangeLauncherRule(private val launcherComponent: ComponentName) : TestWatcher() {
    private lateinit var previousComponentName: ComponentName

    override fun starting(description: Description?) {
        previousComponentName = getDefaultLauncher()

        setDefaultLauncher(launcherComponent)
        super.starting(description)
    }

    override fun finished(description: Description?) {
        super.finished(description)
        // Reset Launcher to previous component
        setDefaultLauncher(previousComponentName)
    }

    private fun getDefaultLauncher(): ComponentName {
        val defaultLauncherCmdOutput =
            uiDevice.executeShellCommand("cmd shortcut get-default-launcher")
        val matches = LAUNCHER_COMPONENT_REGEX.find(defaultLauncherCmdOutput)!!.groupValues
        return ComponentName(matches[1], matches[2])
    }

    fun setDefaultLauncher(componentName: ComponentName) {
        Log.d(TAG, "Setting default launcher to: $componentName")
        uiDevice.executeShellCommand(
            "cmd package set-home-activity --user ${Process.myUserHandle().identifier} " +
                "${componentName.packageName}/${componentName.className}"
        )
        val waitResult = waitToBecomeTrue { getDefaultLauncher() == componentName }
        assertThat(waitResult.result).isEqualTo(WaitResult.WaitSuccess)
        uiDevice.pressHome()
    }

    private companion object {
        const val TAG = "ChangeLauncherRule"
        val LAUNCHER_COMPONENT_REGEX = Regex("ComponentInfo\\{(.*)/(.*)\\}")
    }
}
