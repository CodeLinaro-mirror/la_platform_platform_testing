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

import json

from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.host import cvd
from sdv_test_fw.verification import polling


class LocalCuttlefishDHI(device_host_interaction.DeviceHostInteraction):
    """Implements device interaction with CF locally."""

    @property
    def _instance_id(self) -> str:
        """Target instance identifier for CvdProxy."""
        return str(self._device_info.instance_number)

    def _cvd_status(self) -> device_host_interaction.VMStatus:
        """Retrieves the current status of the VM from cvd.

        Queries the host VM manager for the status of the specific instance and
        parses the JSON response to determine the VM status.

        Returns:
            The current VMStatus of the local CF VM.

        Raises:
            DeviceHostInteractionError: If there is an error retrieving the
            status of the VM.
        """
        self.log.info('Checking status of VM')
        try:
            status_output = self._host_vm_manager.status(self._instance_id)
            status_json = json.loads(status_output)

            if not status_json:
                self.log.info('VM status: VMStatus.UNKNOWN')
                return device_host_interaction.VMStatus.UNKNOWN

            status = device_host_interaction.VMStatus.from_str(
                status_json[0].get('status')
            )
            self.log.info('VM status: %s', status)
            return status
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to get status for local CF VM: {e}'
            ) from e

    @property
    def implementation_info(self):
        return 'local CF VM'

    def prepare(self):
        # No one-time setup tasks required
        self._prepared = True

    def status(self) -> device_host_interaction.VMStatus:
        cvd_status = self._cvd_status()

        # If the VM is running, we check if ADB is reachable. If it is not,
        # we consider the VM suspended.
        if cvd_status == device_host_interaction.VMStatus.RUNNING:
            if not self._adb_device.is_shell_reachable():
                return device_host_interaction.VMStatus.SUSPENDED

        return cvd_status

    def stop(self):
        self.log.info('Stopping VM')
        try:
            self._host_vm_manager.stop(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to stop local CF VM: {e}'
            ) from e

        polling.wait_for_true_or_raise_exception(
            lambda: (
                self._cvd_status() == device_host_interaction.VMStatus.STOPPED
            ),
            exception_msg='VM not stopped after stop',
            exception_class=device_host_interaction.DeviceHostInteractionError,
        )
        self._device_goes_offline()

    def start(self):
        self.log.info('Starting VM')
        # Explicitly passing the config is necessary because `cvd start`
        # defaults to 'sdv_core_instance1', which breaks multi-target/multi-VM
        # testing. The device instance must match the one the VM was originally
        # created with. For simplicity, we use the default SDV config based on
        # the device target and instance number.
        # TODO(467096715): Support custom startup flags.
        default_config_name = self._device_info.default_local_config_name

        try:
            self._host_vm_manager.start(
                self._instance_id,
                extra_args=[f'--config={default_config_name}'],
            )
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to start local CF VM: {e}'
            ) from e

        # Ensure VM is Running again.
        polling.wait_for_true_or_raise_exception(
            lambda: (
                self._cvd_status() == device_host_interaction.VMStatus.RUNNING
            ),
            exception_msg='VM not running after started',
            exception_class=device_host_interaction.DeviceHostInteractionError,
        )
        self._device_goes_online_and_responds()

    def restart(self):
        self.log.info('Restarting VM')
        # The status does not internally change when the VM is restarted.
        # We need to verify the device is online and responsive to ensure
        # restarting has been completed.
        try:
            self._host_vm_manager.restart(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to restart local CF VM: {e}'
            ) from e

        # The `cvd restart` command is synchronous and returns only after the
        # device has completed its boot. Checking for the device to go offline
        # is unreliable and can cause false failures because the device might
        # reboot faster than the check occurs. Therefore, we only verify that
        # the device is online and responsive after the command completes.
        self._device_goes_online_and_responds()

    def powerbtn(self):
        self.log.info('Powerbtn event in VM')
        try:
            self._host_vm_manager.powerbutton(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to trigger power button on local CF VM: {e}'
            ) from e

        # We need to wait until the device is responsive to wake up if it was
        # sleeping.
        self._device_goes_online_and_responds()

    def checkpoint_no_silent_restart(self):
        self.log.warning(
            'No-silent-restart verification is not supported in Cuttlefish.'
        )

    def verify_no_silent_restart(self):
        self.log.warning(
            'No-silent-restart verification is not supported in Cuttlefish.'
        )
