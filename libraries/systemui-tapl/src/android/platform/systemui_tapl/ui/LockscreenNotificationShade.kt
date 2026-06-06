/*
 * Copyright (C) 2022 The Android Open Source Project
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

package android.platform.systemui_tapl.ui

import android.platform.systemui_tapl.ui.quicksettings.QuickQuickSettings
import android.view.Display.DEFAULT_DISPLAY

/** Shade visible from the lockscreen. Its construction is expected to fail if not visible. */
class LockscreenNotificationShade internal constructor(displayId: Int = DEFAULT_DISPLAY) :
    NotificationStack(fromLockscreen = true, displayId = displayId) {
    /**
     * Returns a SystemUI test object representing the Quick Quick Settings element in the
     * Notification Shade.
     */
    val quickQuickSettings: QuickQuickSettings
        get() = QuickQuickSettings(displayId)
}
