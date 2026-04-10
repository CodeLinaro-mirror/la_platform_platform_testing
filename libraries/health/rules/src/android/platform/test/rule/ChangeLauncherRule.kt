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
import android.platform.uiautomatorhelpers.DeviceHelpers.shell
import android.platform.uiautomatorhelpers.WaitResult
import android.platform.uiautomatorhelpers.WaitUtils.waitToBecomeTrue
import android.util.Log
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.runner.Description

/**
 * Changes the default launcher to the given component name and reverting after the test.
 *
 * Can also optionally install the launcher before and uninstall after the test.
 *
 * The rule will result in failures if the install/change is unsuccessful.
 */
class ChangeLauncherRule
@JvmOverloads
constructor(
    private val launcherComponent: ComponentName,
    private val launcherToInstallApkPath: String? = null,
) : TestWatcher() {
    private lateinit var previousComponentName: ComponentName

    override fun starting(description: Description?) {
        previousComponentName = getDefaultLauncher()

        launcherToInstallApkPath?.let { path ->
            val fileCheck = shell("ls $path").trim()
            if (fileCheck != path) {
                throw RuntimeException("APK not found at path: $path. Found: $fileCheck")
            }

            // -r (reinstall), -t (test), -g (grant permissions), --force-queryable, and --user
            val result = shell("pm install -r -t -g --force-queryable --user current $path")
            assertWithMessage("Launcher install failed: $result").that(result).contains("Success")

            val waitResult = waitToBecomeTrue {
                shell("pm list packages ${launcherComponent.packageName}").isNotBlank()
            }
            assertWithMessage("Launcher was not installed")
                .that(waitResult.result)
                .isEqualTo(WaitResult.WaitSuccess)
        }

        setDefaultLauncher(launcherComponent)
        super.starting(description)
    }

    override fun finished(description: Description?) {
        super.finished(description)
        try {
            // Reset Launcher to previous component
            setDefaultLauncher(previousComponentName)
        } finally {
            if (launcherToInstallApkPath != null) {
                val packageName = launcherComponent.packageName
                if (shell("pm list packages $packageName").isBlank()) {
                    Log.d(TAG, "$packageName was not found. Nothing to uninstall.")
                } else {
                    val result = shell("pm uninstall --user current $packageName")
                    assertWithMessage("Launcher install was not able to be uninstalled")
                        .that(result)
                        .contains("Success")
                }
            }
        }
    }

    private fun getDefaultLauncher(): ComponentName {
        val defaultLauncherCmdOutput = shell("cmd shortcut get-default-launcher")
        val matches = LAUNCHER_COMPONENT_REGEX.find(defaultLauncherCmdOutput)!!.groupValues
        return ComponentName(matches[1], matches[2])
    }

    private fun setDefaultLauncher(componentName: ComponentName) {
        Log.d(TAG, "Setting default launcher to: $componentName")
        shell(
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
