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

"""SDV Device Class"""

from typing import Any, Dict

from mobly.controllers import android_device as mobly_android_device
from sdv_test_fw.device import sdv_info
from sdv_test_fw.device.sdv_adb import SdvAdb
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.dhi import dhi_factory
from sdv_test_fw.pwm import power_management
from sdv_test_fw.pwm import power_management_factory


class SdvDevice:

    def __init__(
        self,
        android_device: mobly_android_device.AndroidDevice,
        user_params: Dict[str, Any],
    ) -> None:
        self.__adb = SdvAdb(android_device)
        self.__services = android_device.services

        # Device information to have available even when the device is offline.
        self.info = sdv_info.SdvInfo(self.__adb)

        # Save parameters for lazy initialization.
        self._user_params = user_params
        self._vm_instance = None
        self._pwm_instance = None

    def recover_device(self) -> None:
        """Recovers device controllers if they are left in a dirty state.

        By checking `is not None`, we ensure lazy-loaded controllers that were
        never accessed during the test are not needlessly instantiated during
        teardown.
        """
        # 1. Device-level recovery
        if self._pwm_instance is not None:
            self._pwm_instance.recover_device()

        # 2. Host-level recovery
        if self._vm_instance is not None:
            self._vm_instance.recover_device()

    @property
    def vm(self) -> device_host_interaction.DeviceHostInteraction:
        """Lazy-loaded Device Host Controller (DHI).

        Initializes the controller only when accessed. This avoids raising
        infrastructure-related errors during setup for tests that do not
        require VM interaction.
        """
        if self._vm_instance is None:
            self._vm_instance = dhi_factory.create_dhi_controller(
                self.__adb, self.info, self._user_params
            )
        return self._vm_instance

    @property
    def pwm(self) -> power_management.PowerManagement:
        """Lazy-loaded Power Management Controller (PWM).

        Initializes the controller only when accessed. This avoids raising
        infrastructure-related errors during setup for tests that do not
        require the Power Management component.
        """
        if self._pwm_instance is None:
            self._pwm_instance = (
                power_management_factory.create_power_management_controller(
                    self.vm, self.__adb, self.info
                )
            )
        return self._pwm_instance

    # Get ADB
    def adb(self) -> SdvAdb:
        return self.__adb

    # Get Logcat
    def services(self) -> Any:
        return self.__services
