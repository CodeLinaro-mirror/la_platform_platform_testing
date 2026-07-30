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

from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_info
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.host import host_orchestrator


class RemoteCuttlefishDHI(device_host_interaction.DeviceHostInteraction):
    """Implements device interaction with CF remotely."""

    # Increased timeout to give the device more time to go back online.
    # See b/534710314.
    INCREASED_WAIT_TIMEOUT_SECONDS = 90

    def __init__(
        self,
        adb_device: sdv_adb.SdvAdb,
        device_info: sdv_info.SdvInfo,
        host_vm_manager: host_orchestrator.HostOrchestrator,
        is_multivm_request: bool,
    ):
        """Initializes the RemoteCuttlefishDHI implementation.

        Args:
            adb_device: The SdvAdb object used to interact with the device.
            device_info: The SdvInfo object containing device details.
            host_vm_manager: Remote implementation expects HostOrchestrator
              manager.
            is_multivm_request: Boolean indicating if the request targets a
              multi-VM environment.
        """
        super().__init__(adb_device, device_info, host_vm_manager)
        # Start/Stop actions are not fully functional in Host Orchestrator for
        # multiVM scenarios. Remove overridden initialization when all actions
        # are fully supported.
        self._is_multivm_request = is_multivm_request

    @property
    def _device_id(self) -> int:
        """Returns the identifier of the device for Host Orchestrator.

        Host orchestrator receives requests for devices in a 0 to N_DEVICES-1
        format. It is assumed the devices are in order so the instances
        correlate with the index in the list (e.g., 0 - instance1,
        1 - instance2, 2 - instance3, etc.).

        Returns:
            The zero-based index of the device instance.
        """
        return self._device_info.instance_number - 1

    @property
    def implementation_info(self) -> str:
        return 'remote CF VM'

    def prepare(self):
        # No one-time setup tasks required
        self._prepared = True

    def stop(self):
        # TODO(b/505240108): Start/Stop do not work in multiVM scenarios.
        if self._is_multivm_request:
            raise device_host_interaction.DeviceHostInteractionError(
                'Stopping a VM is not supported in multiVM scenarios.'
            )

        self.log.info('Stopping VM')
        try:
            self._host_vm_manager.stop(self._device_id)
        except host_orchestrator.HostOrchestratorError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to stop remote CF VM: {e}'
            ) from e

        # Host Orchestrator internally ensures the action completes before
        # returning, so we simply need to verify the device goes offline.
        self._device_goes_offline()

    def start(self):
        # TODO(b/505240108): Start/Stop do not work for multiVM scenarios.
        if self._is_multivm_request:
            raise device_host_interaction.DeviceHostInteractionError(
                'Starting a VM is not supported in multiVM scenarios.'
            )

        self.log.info('Starting VM')
        try:
            self._host_vm_manager.start(self._device_id)
        except host_orchestrator.HostOrchestratorError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to start remote CF VM: {e}'
            ) from e

        # Host Orchestrator internally ensures the action completes before
        # returning, so we simply need to verify the device is back online.
        self._device_goes_online_and_responds(
            timeout=self.INCREASED_WAIT_TIMEOUT_SECONDS
        )

    def restart(self):
        # TODO(b/510634395): Restart do not work in multiVM scenarios.
        if self._is_multivm_request:
            raise device_host_interaction.DeviceHostInteractionError(
                'Restarting a VM is not supported in multiVM scenarios.'
            )

        self.log.info('Restarting VM')
        try:
            self._host_vm_manager.restart(self._device_id)
        except host_orchestrator.HostOrchestratorError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to restart remote CF VM: {e}'
            ) from e

        # Host Orchestrator internally ensures the action completes before
        # returning, so we simply need to verify the device is still online.
        self._device_goes_online_and_responds()

    def powerbtn(self):
        self.log.info('Powerbtn event in VM')
        try:
            self._host_vm_manager.powerbtn(self._device_id)
        except host_orchestrator.HostOrchestratorError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to trigger power button on remote CF VM: {e}'
            ) from e

        # Host Orchestrator internally ensures the action completes before
        # returning, so we simply need to verify the device is back online.
        self._device_goes_online_and_responds()

    def status(self) -> device_host_interaction.VMStatus:
        self.log.info('Checking status of VM')
        try:
            status_output = self._host_vm_manager.status(self._device_id)
            cvd_status = device_host_interaction.VMStatus.from_str(
                status_output.status
            )
            # If the VM is running, we check if ADB is reachable. If it is not,
            # we consider the VM suspended.
            if cvd_status == device_host_interaction.VMStatus.RUNNING:
                if not self._adb_device.is_shell_reachable():
                    cvd_status = device_host_interaction.VMStatus.SUSPENDED
            self.log.info('VM status: %s', cvd_status)
            return cvd_status
        except host_orchestrator.HostOrchestratorError as e:
            raise device_host_interaction.DeviceHostInteractionError(
                f'Failed to get status of remote CF VM: {e}'
            ) from e

    def checkpoint_no_silent_restart(self):
        self.log.warning(
            'No-silent-restart verification is not supported in Cuttlefish.'
        )

    def verify_no_silent_restart(self):
        self.log.warning(
            'No-silent-restart verification is not supported in Cuttlefish.'
        )
