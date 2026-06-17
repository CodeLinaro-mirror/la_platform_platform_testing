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
from sdv_test_fw.host import qvm_manager
from sdv_test_fw.verification import polling


class HardwareDHI(device_host_interaction.DeviceHostInteraction):
    """Implements device interaction with Hardware."""

    # Map QNX hypervisor states to standardized DHI states
    _STATUS_MAP = {
        qvm_manager.QvmStatus.RUNNING: device_host_interaction.VMStatus.RUNNING,
        qvm_manager.QvmStatus.SUSPENDED: (
            device_host_interaction.VMStatus.SUSPENDED
        ),
        qvm_manager.QvmStatus.NOT_AVAILABLE: (
            device_host_interaction.VMStatus.STOPPED
        ),
        qvm_manager.QvmStatus.UNKNOWN: device_host_interaction.VMStatus.UNKNOWN,
    }

    def _device_wakes_up(self):
        """Waits for the device to wake up.

        Polls the VM status until it is running. Status manager in HW takes
        into consideration the SUSPENDED state without having to rely on ADB
        responsiveness. We consider the device has woken up if the VM is
        running again.

        Raises:
            DeviceHostInteractionError: If the device fails to wake up within
            the timeout period.
        """
        self.log.info('Waiting for VM to wake up')

        # Ensure VM is not Suspended anymore: [Suspended] -> [Running]
        polling.wait_for_true_or_raise_exception(
            self.is_running,
            exception_msg='Device did not wake up after powerbtn',
            exception_class=device_host_interaction.DeviceHostInteractionError,
            timeout=30,
        )

    @property
    def implementation_info(self):
        return 'hardware'

    def prepare(self):
        """Prepare DHI before test.

        Full support of VM interaction in HW requires both host side and device
        side preparation. This is required to pre-store the pid of the QVM
        processes and enable fake powerbtn.
        """
        self.log.info('Preparing VM for DHI interaction')
        try:
            # Host side preparation.
            self._host_vm_manager.prepare_vm(self._device_info.qvm_guest_name)

            # Device side preparation to support powerbtn action.
            cmd = self._host_vm_manager.get_device_enable_powerbtn_cmd(
                self._device_info.qvm_guest_name
            )
            self._adb_device.execute_shell_command(cmd)
            self.log.info(
                'Fake powerbtn enabled in %s', self._device_info.qvm_guest_name
            )
        except Exception as e:
            # Catching Exception handles both qvm_manager.QvmManagerError
            # and any ADB-related shell execution errors.
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to prepare HW VM: {e}'
            ) from e

        self._prepared = True

    def status(self) -> device_host_interaction.VMStatus:
        self.log.info('Checking status of VM')
        try:
            qvm_status = self._host_vm_manager.get_vm_status(
                self._device_info.qvm_guest_name
            )

            status = self._STATUS_MAP.get(
                qvm_status, device_host_interaction.VMStatus.UNKNOWN
            )

            self.log.info('VM status: %s', status)
            return status

        except qvm_manager.QvmManagerError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to get status for HW VM: {e}'
            ) from e

    def powerbtn(self):
        if not self._prepared:
            raise device_host_interaction.DeviceHostInteractionError(
                'powerbtn requires VM preparation. Ensure to call prepare() '
                'once in setup before using.'
            )
        self.log.info('Powerbtn event in VM')
        try:
            self._host_vm_manager.powerbtn(self._device_info.qvm_guest_name)
        except qvm_manager.QvmManagerError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to trigger power button on HW VM: {e}'
            ) from e

        self._device_wakes_up()
        # TODO(b/512371678): Call also _device_goes_online_and_responds()

    def checkpoint_no_silent_restart(self):
        self.log.info('Updating VM checkpoint.')
        try:
            self._host_vm_manager.update_vm_pid(
                self._device_info.qvm_guest_name
            )
        except qvm_manager.QvmManagerError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to set checkpoint for no silent restart check: {e}'
            ) from e

    def verify_no_silent_restart(self):
        self.log.info('Verifying VM has not been silently restarted.')
        try:
            current_pid = self._host_vm_manager.get_current_vm_pid(
                self._device_info.qvm_guest_name
            )
            stored_pid = self._host_vm_manager.get_stored_vm_pid(
                self._device_info.qvm_guest_name
            )

            if current_pid != stored_pid:
                raise device_host_interaction.DeviceHostInteractionError(
                    f'VM {self._device_info.qvm_guest_name} restarted silently.'
                    f' VM process PID changed from {stored_pid} to'
                    f' {current_pid}.'
                )
        except qvm_manager.QvmManagerError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to verify VM has not been silently restarted: {e}'
            ) from e

    # Not implemented methods must raise an error to ensure they are not used.
    # Move methods up once supported.
    def stop(self):
        self._not_implemented_error('stop')

    def start(self):
        self._not_implemented_error('start')

    def restart(self):
        self._not_implemented_error('restart')
