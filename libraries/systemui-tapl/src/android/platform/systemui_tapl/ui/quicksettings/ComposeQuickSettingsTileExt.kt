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

package android.platform.systemui_tapl.ui.quicksettings

import android.platform.systemui_tapl.ui.BatteryDialog
import android.platform.systemui_tapl.ui.BluetoothDetailsView
import android.platform.systemui_tapl.ui.BluetoothDialog
import android.platform.systemui_tapl.ui.CastDetailsView
import android.platform.systemui_tapl.ui.HearingDevicesDialog
import android.platform.systemui_tapl.ui.InternetDetailsView
import android.platform.systemui_tapl.ui.InternetDialog
import android.platform.systemui_tapl.ui.ModesDetailsView
import android.platform.systemui_tapl.ui.ModesDialog

fun ComposeQuickSettingsTile.clickInternetTileToOpenDialog(): InternetDialog {
    click()
    return InternetDialog(displayId)
}

/** Clicks the internet tile to open the internet details view. */
fun ComposeQuickSettingsTile.clickInternetTileToOpenDetailsView(): InternetDetailsView {
    click()
    return InternetDetailsView(displayId)
}

fun ComposeQuickSettingsTile.clickWifiTileToOpenDialog(): InternetDialog {
    clickToOpenDialogOnDualTarget()
    return InternetDialog(displayId)
}

/** Clicks the wifi tile to open the internet details view. */
fun ComposeQuickSettingsTile.clickWifiTileToOpenDetailsView(): InternetDetailsView {
    clickToOpenDialogOnDualTarget()
    return InternetDetailsView(displayId)
}

fun ComposeQuickSettingsTile.clickBluetoothTileToOpenDialog(): BluetoothDialog {
    clickToOpenDialogOnDualTarget()
    return BluetoothDialog(displayId)
}

/** Clicks the bluetooth tile to open the bluetooth details view. */
fun ComposeQuickSettingsTile.clickBluetoothTileToOpenDetailsView(): BluetoothDetailsView {
    clickToOpenDialogOnDualTarget()
    return BluetoothDetailsView(displayId)
}

fun ComposeQuickSettingsTile.clickFlashlightTileToOpenDialog(): FlashlightDialog {
    clickToOpenDialogOnDualTarget()
    return FlashlightDialog(displayId)
}

fun ComposeQuickSettingsTile.clickModesTileToOpenDialog(): ModesDialog {
    clickToOpenDialogOnDualTarget()
    return ModesDialog(displayId)
}

/** Clicks the modes tile to open the modes details view. */
fun ComposeQuickSettingsTile.clickModesTileToOpenDetailsView(): ModesDetailsView {
    clickToOpenDialogOnDualTarget()
    return ModesDetailsView(displayId)
}

fun ComposeQuickSettingsTile.clickBatteryTileToOpenDialog(): BatteryDialog {
    click()
    return BatteryDialog(displayId)
}

fun ComposeQuickSettingsTile.clickHearingDevicesToOpenDialog(): HearingDevicesDialog {
    click()
    return HearingDevicesDialog(displayId)
}

/** Clicks the cast tile to open the cast details view. */
fun ComposeQuickSettingsTile.clickCastTileToOpenDetailsView(): CastDetailsView {
    click()
    return CastDetailsView(displayId)
}

private fun ComposeQuickSettingsTile.clickToOpenDialogOnDualTarget() {
    if (isSmallTile) {
        longPress()
    } else {
        click()
    }
}

/** Returns a Toggleable behavior for a dual target tile, regardless of the tile size. */
fun ComposeQuickSettingsTile.getToggleableBehaviorForDualTarget(): Toggleable {
    return if (isSmallTile) {
        getBehavior<Toggleable>()!!
    } else {
        getBehavior<ToggleableDualTarget>()!!
    }
}
