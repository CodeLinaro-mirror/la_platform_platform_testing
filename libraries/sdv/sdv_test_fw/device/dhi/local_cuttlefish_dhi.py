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

from sdv_test_fw.device.dhi import device_host_interaction
from sdv_test_fw.host import cvd
from sdv_test_fw.verification import polling


class LocalCuttlefishDHI(device_host_interaction.DeviceHostInteraction):
    """Implements device interaction with CF locally."""

    def __init__(self, adb_device, device_info):
        super().__init__(adb_device, device_info)
        self._cvd_proxy = cvd.CvdProxy()

    @property
    def _multivm_request(self) -> bool:
        """Returns whether the request targets a secondary VM.

        This check is necessary because certain local cvd actions are only
        fully functional when targeting the primary instance.

        Returns:
            bool: True if the request targets an instance other than device1,
            False otherwise.
        """
        return self._device_info.instance_number > 1

    @property
    def _instance_id(self) -> str:
        """Target instance identifier for CvdProxy."""
        return str(self._device_info.instance_number)

    @property
    def implementation_info(self):
        return 'local CF VM'

    def cleanup_tasks(self):
        # No cleanup tasks required
        pass

    def status(self) -> device_host_interaction.VMStatus:
        self._log_info_dhi('Checking status of VM')
        try:
            status_output = self._cvd_proxy.status(self._instance_id)
            status_json = json.loads(status_output)

            if not status_json:
                self._log_info_dhi('VM status: VMStatus.UNKNOWN')
                return device_host_interaction.VMStatus.UNKNOWN

            status = device_host_interaction.VMStatus.from_str(
                status_json[0].get('status')
            )
            self._log_info_dhi(f'VM status: {status}')
            return status
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to get status for local CF VM: {e}'
            ) from e

    def stop(self):
        # TODO(497740110): Remove exception once issue is fixed.
        if self._multivm_request:
            raise device_host_interaction.DeviceHostInteractionError(
                'Stopping a VM is not supported locally in a multi-VM'
                ' environment. See b/497740110.'
            )

        # Expected beginning and end status:
        #   [Running] -> Stopped
        self._log_info_dhi('Stopping VM')
        try:
            self._cvd_proxy.stop(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to stop local CF VM: {e}'
            ) from e

        polling.wait_for_true_or_raise_exception(
            lambda: self._is_stopped(),
            exception_msg='VM not stopped after stop',
            exception_class=device_host_interaction.DeviceHostInteractionError,
        )
        self._device_goes_offline()

    def start(self):
        # TODO(497740110): Remove exception once issue is fixed.
        if self._multivm_request:
            raise device_host_interaction.DeviceHostInteractionError(
                'Starting a VM is not supported locally in a multi-VM'
                ' environment. See b/497740110.'
            )

        self._log_info_dhi('Starting VM')
        # Expected beginning and end status:
        #   [Stopped] -> Running
        try:
            self._cvd_proxy.start(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to start local CF VM: {e}'
            ) from e

        polling.wait_for_true_or_raise_exception(
            lambda: self._is_running(),
            exception_msg='VM not running after started',
            exception_class=device_host_interaction.DeviceHostInteractionError,
        )
        self._device_goes_online_and_responds()

    def restart(self):
        self._log_info_dhi('Restarting VM')
        # The status does not internally change even if the VM is restarted.
        # We need to verify the device is online and responsive to ensure
        # restarting has been completed.
        # Expected status: [Running]
        try:
            self._cvd_proxy.restart(self._instance_id)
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

    def powerwash(self):
        self._log_info_dhi('Powerwashing VM')
        # The status does not internally change even if the VM is powerwashed.
        # We need to verify the device is online and responsive to ensure
        # powerwashing has been completed.
        # Expected status: [Running]
        try:
            self._cvd_proxy.powerwash(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to powerwash local CF VM: {e}'
            ) from e

        # The `cvd powerwash` command is synchronous and returns only after the
        # device has completed its boot. Checking for the device to go offline
        # is unreliable and can cause false failures because the device might
        # reboot faster than the check occurs. Therefore, we only verify that
        # the device is online and responsive after the command completes.
        self._device_goes_online_and_responds()

    def powerbtn(self):
        self._log_info_dhi('Powerbtn event in VM')
        # Expected status: [Running]
        # We need to wait until the device is responsive to wake up if it was
        # sleeping.
        try:
            self._cvd_proxy.powerbutton(self._instance_id)
        except cvd.CvdError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to trigger power button on local CF VM: {e}'
            ) from e

        self._device_goes_online_and_responds()
