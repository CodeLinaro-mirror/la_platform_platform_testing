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

from sdv_test_fw.device import sdv_info
from sdv_test_fw.device.dhi import dhi_factory
from sdv_test_fw.device.sdv_adb import SdvAdb


class SdvDevice:

    def __init__(self, android_device, user_params):
        self.__adb = SdvAdb(android_device)
        self.__services = android_device.services

        # Device information to have available even when the device is offline.
        self.info = sdv_info.SdvInfo(self.__adb)

        # Save parameters for lazy initialization.
        self._user_params = user_params
        self._vm_instance = None

    @property
    def vm(self):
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

    # Get ADB
    def adb(self):
        return self.__adb

    # Get Logcat
    def services(self):
        return self.__services
