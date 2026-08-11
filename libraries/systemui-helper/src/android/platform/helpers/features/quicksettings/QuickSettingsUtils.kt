/*
 * Copyright (C) 2025 The Android Open Source Project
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

package android.platform.helpers.features.quicksettings

import android.content.Context
import android.platform.helpers.ShadeUtils.isDesktopStatusBarConfig
import android.platform.helpers.ShadeUtils.isDualShadeConfig
import android.platform.uiautomatorhelpers.DeviceHelpers
import com.android.systemui.Flags.qsLayoutMode
import com.android.systemui.Flags.qsTileDetailedView

object QuickSettingsUtils {

    /**
     * Indicates if the tile detailed view feature is enabled (open dialogs inline in Quick
     * Settings).
     */
    @JvmStatic
    fun isTileDetailedViewEnabled(): Boolean {
        return qsTileDetailedView() && isDualShadeConfig()
    }

    /** Indicates if Quick Settings Layout Mode is enabled. */
    @JvmStatic
    @JvmOverloads
    fun isQsLayoutModeEnabled(context: Context = DeviceHelpers.context): Boolean {
        return qsLayoutMode() && !isDesktopStatusBarConfig(context)
    }
}
