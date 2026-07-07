# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

"""Power Management (PWM) Factory.

The controller instantiation depends on whether the device is an SDV or IVI
target.
"""

from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_info
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.pwm import power_management
from sdv_test_fw.pwm import power_management_ivi
from sdv_test_fw.pwm import power_management_sdv


def create_power_management_controller(
    dhi_controller: device_host_interaction.DeviceHostInteraction,
    adb_device: sdv_adb.SdvAdb,
    device_info: sdv_info.SdvInfo,
) -> power_management.PowerManagement:
    """Instantiates and returns the appropriate PWM controller for the device.

    Args:
        dhi_controller: The DeviceHostInteraction instance for host actions.
        adb_device: The SdvAdb object used to interact with the device.
        device_info: The SdvInfo object containing device architecture details.

    Returns:
        An instance of a subclass of PowerManagement.

    Raises:
        PowerManagementError: If the device architecture is unknown.
    """
    if device_info.is_sdv:
        adb_device.log().info('[PWM] SDV Power Management controller')
        return power_management_sdv.PowerManagementSdv(
            dhi_controller, adb_device, device_info
        )

    if device_info.is_ivi:
        adb_device.log().info('[PWM] IVI Power Management controller')
        return power_management_ivi.PowerManagementIvi(
            dhi_controller, adb_device, device_info
        )

    raise power_management.PowerManagementError(
        'Unknown device architecture for Power Management.'
    )
