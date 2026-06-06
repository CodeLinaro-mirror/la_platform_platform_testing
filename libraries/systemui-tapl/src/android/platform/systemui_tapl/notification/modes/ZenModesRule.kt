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

package android.platform.systemui_tapl.notification.modes

import android.content.Context
import android.util.Log
import com.android.settingslib.notification.modes.ZenMode
import com.android.settingslib.notification.modes.ZenModesBackend
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class ZenModesRule(
    private val zenModeBackend: ZenModesBackend,
    private val shouldBeActive: (ZenMode) -> Boolean,
) : TestWatcher() {

    constructor(
        context: Context,
        shouldBeActive: (ZenMode) -> Boolean,
    ) : this(zenModeBackend = ZenModesBackend.getInstance(context), shouldBeActive = shouldBeActive)

    private var activeModesIds: Set<String> = emptySet()

    override fun starting(description: Description) {
        super.starting(description)
        activeModesIds = buildSet {
            zenModeBackend.modes.forEach { mode ->
                if (mode.isActive) add(mode.id)
                zenModeBackend.setActive(mode, shouldBeActive(mode))
            }
        }
    }

    override fun finished(description: Description) {
        zenModeBackend.modes.forEach { mode ->
            zenModeBackend.setActive(mode, mode.id in activeModesIds)
        }
        super.finished(description)
    }

    private fun ZenModesBackend.setActive(mode: ZenMode, active: Boolean) {
        if (mode.isActive == active) return
        if (active) {
            activateMode(mode, null)
            Log.d("ZenModesRule", "activated: $mode")
        } else {
            deactivateMode(mode)
            Log.d("ZenModesRule", "deactivated: $mode")
        }
    }
}
