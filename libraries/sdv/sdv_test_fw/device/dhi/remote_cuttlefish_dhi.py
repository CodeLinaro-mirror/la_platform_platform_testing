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

from sdv_test_fw.device.dhi import device_host_interaction
from sdv_test_fw.host import host_orchestrator


class RemoteCuttlefishDHI(device_host_interaction.DeviceHostInteraction):
    """Implements device interaction with CF remotely."""

    @property
    def _device_id(self) -> int:
        """Returns the identifier of the device for Host Orchestrator."""
        # Host orchestrator receives requests for devices in a 0 to N_DEVICES-1
        # format. It is assumed the devices are in order so the instances
        # correlate with the index in the list (e.g., 0 - instance1,
        # 1 - instance2, 2 - instance3, etc.).
        return self._device_info.instance_number - 1

    @property
    def implementation_info(self):
        return 'remote CF VM'

    def cleanup_tasks(self):
        # No cleanup tasks required
        pass

    # Not implemented methods must raise an error to ensure they are not used.
    # Move methods up once supported.
    def status(self) -> device_host_interaction.VMStatus:
        self._not_implemented_error('status')

    def stop(self):
        self._not_implemented_error('stop')

    def start(self):
        self._not_implemented_error('start')

    def restart(self):
        self._not_implemented_error('restart')

    def powerwash(self):
        self._not_implemented_error('powerwash')

    def powerbtn(self):
        self._not_implemented_error('powerbtn')
