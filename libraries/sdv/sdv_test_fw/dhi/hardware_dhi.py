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

from sdv_test_fw.dhi import device_host_interaction


class HardwareDHI(device_host_interaction.DeviceHostInteraction):
    """Implements device interaction with Hardware."""

    @property
    def implementation_info(self):
        return 'hardware'

    def prepare(self):
        """Prepare DHI before test.

        Full support of VM interaction in HW requires both host side and device
        side preparation. This is required to pre-store the pid of the QVM
        processes and enable fake powerbtn.
        """
        self._log_info_dhi('Preparing VM for DHI interaction')
        try:
            # Host side preparation.
            self._host_manager.prepare_vm(self._device_info.qvm_guest_name)

            # Device side preparation to support powerbtn action.
            cmd = self._host_manager.get_device_enable_powerbtn_cmd(
                self._device_info.qvm_guest_name
            )
            self._adb_device.execute_shell_command(cmd)
            self._log_info_dhi(
                f'Fake powerbtn enabled in {self._device_info.qvm_guest_name}'
            )
        except Exception as e:
            # Catching Exception handles both qvm_manager.QvmManagerError
            # and any ADB-related shell execution errors.
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to prepare HW VM: {e}'
            ) from e

        self._prepared = True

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

    def powerbtn(self):
        self._not_implemented_error('powerbtn')
