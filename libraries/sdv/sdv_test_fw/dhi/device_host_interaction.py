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

import abc
import enum
import logging
from typing import Any

from mobly import signals
from mobly.controllers.android_device_lib import adb
from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_info


class DeviceHostInteractionError(signals.ControllerError):
    """Base exception for all Device Host Interaction (DHI) errors."""

    pass


class VMStatus(enum.Enum):
    """Standardized status states for the device host.

    There are other states available in cvd (e.g. Starting). However, we only
    include those that are observable from the DHI lifecycle point of view.
    DHI waits until an action is fully completed before returning.
    The state transitions per action are the following:

    - No action: [running]
    - Stop: [running] -> [stopped]
    - Start: [stopped] -> [running]
    - Restart: [running] -> [running]
    - Powerbtn: [suspended] -> [running]

    Note on SUSPENDED: This state indicates the VM is running but the device
    is in a paused state (e.g., Suspend-to-RAM). While this status is not
    reported by 'cvd status', we support it to cover the full lifecycle. The
    device is not reachable via adb() when suspended.
    """

    RUNNING = 'running'
    SUSPENDED = 'suspended'
    STOPPED = 'stopped'
    UNKNOWN = 'unknown'

    @classmethod
    def from_str(cls, value: str | None):
        if value is None:
            logging.warning('DHI: VM status missing (None)')
            return cls.UNKNOWN
        try:
            return cls(value.lower())
        except ValueError:
            logging.warning(f'DHI: Unknown VM status received: {value}')
            return cls.UNKNOWN


class DhiLoggerAdapter(logging.LoggerAdapter):
    """Adds [DHI|instance_name] prefix to all log messages."""

    def process(self, msg, kwargs):
        instance_name = self.extra.get('instance_name')
        return f'[DHI|{instance_name}] {msg}', kwargs


class DeviceHostInteraction(abc.ABC):
    """Device Host Interaction Interface

    Allows for a common interface to communicate and interact with the device
    host
    """

    def __init__(
        self,
        adb_device: sdv_adb.SdvAdb,
        device_info: sdv_info.SdvInfo,
        host_vm_manager: Any,
    ):
        """Initializes the Device Host Interaction interface.

        Args:
            adb_device: The SdvAdb object used to interact with the device.
            device_info: The SdvInfo object containing device details.
            host_vm_manager: The host VM manager instance used in the
              implementation.
        """
        self._adb_device = adb_device
        self._device_info = device_info
        self._host_vm_manager = host_vm_manager
        # Flag to track if the prepare() method has been called to raise error
        # in the DHI actions that require previous setup.
        self._prepared = False

        self.log = DhiLoggerAdapter(
            logging.getLogger(__name__),
            {'instance_name': device_info.instance_name},
        )

    def _not_implemented_error(self, name: str):
        """Raises NotImplementedError with information about the method.

        Args:
            name: The name of the method that is not implemented.

        Raises:
            NotImplementedError: Providing information about the missing
            implementation.
        """
        raise NotImplementedError(
            f'{name} has not been implemented for {self.implementation_info}.'
            ' Please make sure you are running the test in the right'
            ' environment'
        )

    def _device_goes_offline(self):
        """Waits for the device to go offline.

        Raises:
            DeviceHostInteractionError: If the device fails to go offline or an
            exception occurs.
        """
        self.log.info('Waiting for VM to be offline.')
        try:
            self._adb_device.wait_for_device_offline()
        except Exception as e:
            raise DeviceHostInteractionError(
                f'Device failed to go offline: {e}'
            ) from e

    def _device_goes_online_and_responds(
        self, timeout: int = sdv_adb.SdvAdb.DEFAULT_WAIT_TIMEOUT_SECONDS
    ):
        """Waits for the device to go online and respond to ADB shell commands.

        Args:
            timeout: The maximum time to wait for the device to go online, in
              seconds.

        Raises:
            DeviceHostInteractionError: If the device fails to go online, times
            out, or is unreachable by ADB.
        """
        self.log.info('Waiting for VM to be online.')
        try:
            self._adb_device.wait_for_device_online(timeout=timeout)
        except adb.AdbTimeoutError as e:
            raise DeviceHostInteractionError(
                f'Device failed to go online: {e}'
            ) from e

        if not self._adb_device.is_shell_reachable():
            raise DeviceHostInteractionError('Device is not reachable by ADB')

    def is_running(self) -> bool:
        """Checks if the VM is currently in the RUNNING state.

        Returns:
            True if running, False otherwise.
        """
        return self.status() == VMStatus.RUNNING

    def is_suspended(self) -> bool:
        """Checks if the VM is currently in the SUSPENDED state.

        Returns:
            True if suspended, False otherwise.
        """
        return self.status() == VMStatus.SUSPENDED

    @property
    @abc.abstractmethod
    def implementation_info(self) -> str:
        """String with information about the implementation class."""

    @abc.abstractmethod
    def prepare(self):
        """Run one-time setup requirements for DHI.

        This is expected to be called once in setup_class for those that
        requires DHI functionality to ensure full support.

        Important: Must set self._prepared flag to True once completed.

        Raises:
            DeviceHostInteractionError: There is any error during the process
            that prevents from preparing the VM.
        """

    def recover_device(self) -> None:
        """Recovers the VM to a RUNNING state if it was left suspended or stopped.

        This acts as the DHI recovery layer. If a test crashes while the
        VM is suspended or stopped, this ensures the VM is turned back on for
        the next test case.
        """
        try:
            current_status = self.status()
            if current_status == VMStatus.RUNNING:
                self.log.debug('VM is currently RUNNING. No recovery needed.')
                return

            if current_status == VMStatus.SUSPENDED:
                self.log.info(
                    'VM left in SUSPENDED state after test failure. Waking it'
                    ' up via powerbtn...'
                )
                self.powerbtn()
            elif current_status == VMStatus.STOPPED:
                self.log.info(
                    'VM left in STOPPED state after test failure. Starting'
                    ' it...'
                )
                self.start()
            else:
                raise DeviceHostInteractionError(
                    f'VM is in an unrecoverable state: {current_status.name}. '
                    'Cannot safely proceed with subsequent tests.'
                )
        except Exception as e:
            self.log.error('Failed to recover VM state: %s', e)
            raise signals.TestAbortClass(
                f'VM left in an unrecoverable state. Aborting test suite: {e}'
            ) from e

    @abc.abstractmethod
    def status(self) -> VMStatus:
        """Retrieves the status of the device host.

        Returns:
            VMStatus: The standardized state of the device.
        """

    @abc.abstractmethod
    def stop(self):
        """Stops a running VM.

        The internal logic ensures the VM stops and it is offline before
        returning.

        Raises:
            DeviceHostInteractionError: There is any error during the process
            that prevents the VM from stopping.
        """

    @abc.abstractmethod
    def start(self):
        """Starts a stopped VM.

        The internal logic ensures the VM starts and it is online and responsive
        before returning.

        The VM must be started using the same instance name it was originally
        created with. Implementations must explicitly provide the default
        configuration if the underlying host tool does not persist its config
        automatically.

        Raises:
            DeviceHostInteractionError: There is any error during the process
            that prevents the VM from starting.
        """

    @abc.abstractmethod
    def restart(self):
        """Restarts a running VM.

        The internal logic ensures the VM restarts and it is online again and
        responsive before returning.

        Raises:
            DeviceHostInteractionError: There is any error during the process
            that impedes the VM to restart.
        """

    @abc.abstractmethod
    def powerbtn(self):
        """Triggers a power button event on the VM.

        Awakes a suspended device or does nothing if the device is not
        suspended.

        The internal logic ensures the VM is awake and responsive before
        returning.

        Raises:
            DeviceHostInteractionError: There is any error while triggering
            the power button event.
        """

    @abc.abstractmethod
    def checkpoint_no_silent_restart(self):
        """Captures checkpoint for verify_no_silent_restart.

        This captures a signature of the active VM (e.g., the host process
        identifier) to establish a baseline. Subsequent calls to
        `verify_no_silent_restart` will compare the VM's live state against this
        checkpoint to detect any silent restarts (b/484317350).

        This should be called at the specific point in the test lifecycle from
        which silent restarts must be monitored.

        Raises:
            DeviceHostInteractionError: If capturing the checkpoint fails.
        """

    @abc.abstractmethod
    def verify_no_silent_restart(self):
        """Verifies that the VM has not silently restarted since the last checkpoint.

        Compares the live VM state against the baseline captured by
        `checkpoint_no_silent_restart`. If the VM has silently restarted, a
        `DeviceHostInteractionError` is raised, as it is considered an infra
        error.

        Raises:
            DeviceHostInteractionError: If a silent restart has occurred, or if
            retrieving the live VM state for comparison fails.
        """
