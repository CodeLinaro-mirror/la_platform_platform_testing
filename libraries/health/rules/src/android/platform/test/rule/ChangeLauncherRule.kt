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
import android.platform.uiautomatorhelpers.WaitUtils.ensureThat
import android.util.Log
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

    // Dynamically fetch the current foreground (human) user ID
    // Useful in HSUM environments
    private val foregroundUserId: Int by lazy {
        shell("am get-current-user").trim().toInt()
    }

    override fun starting(description: Description?) {
        previousComponentName = getDefaultLauncher()

        launcherToInstallApkPath?.let { path ->
            val fileCheck = shell("ls $path").trim()
            if (fileCheck != path) {
                throw RuntimeException("APK not found at path: $path. Found: $fileCheck")
            }

            // -r (reinstall), -t (test), -g (grant permissions), --force-queryable, and --user
            val result = shell(
                "pm install -r -t -g --force-queryable --user $foregroundUserId $path")
            assertWithMessage("Launcher install failed: $result").that(result).contains("Success")

            ensureThat(errorProvider = { "Launcher was not installed for user $foregroundUserId" }) {
                shell("pm list packages --user $foregroundUserId ${launcherComponent.packageName}")
                    .isNotBlank()
            }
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
                if (shell("pm list packages --user $foregroundUserId $packageName").isBlank()) {
                    Log.d(TAG, "$packageName was not found for user $foregroundUserId." +
                        " Nothing to uninstall.")
                } else {
                    ensureThat(
                        errorProvider = { "Launcher $packageName was not able to be uninstalled" }
                    ) {
                        shell("pm uninstall --user $foregroundUserId $packageName")
                            .contains("Success")
                    }
                }
            }
        }
    }

    private fun getDefaultLauncher(): ComponentName {
        val defaultLauncherCmdOutput =
            shell("cmd shortcut get-default-launcher --user $foregroundUserId")
        val matches = LAUNCHER_COMPONENT_REGEX.find(defaultLauncherCmdOutput)!!.groupValues
        return ComponentName(matches[1], matches[2])
    }

    private fun setDefaultLauncher(componentName: ComponentName) {
        Log.d(TAG, "Setting default launcher to: $componentName")
        val result = shell(
            "cmd package set-home-activity --user $foregroundUserId " +
                "${componentName.packageName}/${componentName.className}"
        )
        if (!result.contains("Success")) {
            throw RuntimeException("Failed to set default launcher: $result")
        }

        ensureThat { getDefaultLauncher() == componentName }
        uiDevice.pressHome()
        ensureThat { uiDevice.currentPackageName == componentName.packageName }
    }

    private companion object {
        const val TAG = "ChangeLauncherRule"
        val LAUNCHER_COMPONENT_REGEX = Regex("ComponentInfo\\{(.*)/(.*)\\}")
    }
}
