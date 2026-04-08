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

from mobly import signals
from mobly.controllers.android_device_lib import adb


class DeviceHostInteractionError(signals.ControllerError):
    """Base exception for all Device Host Interaction (DHI) errors."""

    pass


class VMStatus(enum.Enum):
    """Standardized status states for the device host.

    The values are based on the states of a Cuttlefish Virtual Device (cvd),
    as it serves as the reference implementation for other architectures.
    """

    STARTING = 'starting'
    RUNNING = 'running'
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


class DeviceHostInteraction(abc.ABC):
    """Device Host Interaction Interface

    Allows for a common interface to communicate and interact with the device
    host
    """

    def __init__(self, adb_device, device_info, host_manager):
        self._adb_device = adb_device
        self._device_info = device_info
        self._host_manager = host_manager

    def _not_implemented_error(self, name):
        """Raises NotImplementedError with information about the method"""
        raise NotImplementedError(
            f'{name} has not been implemented for {self.implementation_info}.'
            ' Please make sure you are running the test in the right'
            ' environment'
        )

    def _log_info_dhi(self, log):
        logging.info(f'[DHI|{self._device_info.instance_name}] {log}')

    def _device_goes_offline(self):
        self._log_info_dhi('Waiting for VM to be offline.')
        try:
            self._adb_device.wait_for_device_offline()
        except Exception as e:
            raise DeviceHostInteractionError(
                f'Device failed to go offline: {e}'
            ) from e

    def _device_goes_online_and_responds(self):
        self._log_info_dhi('Waiting for VM to be online.')
        try:
            self._adb_device.wait_for_device_online()
        except adb.AdbTimeoutError as e:
            raise DeviceHostInteractionError(
                f'Device failed to go online: {e}'
            ) from e

        if not self._adb_device.is_shell_reachable():
            raise DeviceHostInteractionError('Device is not reachable by ADB')

    def _is_running(self) -> bool:
        """Checks if the VM is currently in the RUNNING state.

        Returns:
            True if running, False otherwise.
        """
        return self.status() == VMStatus.RUNNING

    def _is_stopped(self) -> bool:
        """Checks if the VM is currently in the STOPPED state.

        Returns:
            True if stopped, False otherwise.
        """
        return self.status() == VMStatus.STOPPED

    @property
    @abc.abstractmethod
    def implementation_info(self):
        """String with information about the implementation class."""

    @abc.abstractmethod
    def cleanup_tasks(self):
        """Run tasks required in the host at the end of a test"""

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
    def powerwash(self):
        """Re-initializes and restarts the VM.

        The internal logic ensures the VM is online again and responsive before
        returning.

        Raises:
            DeviceHostInteractionError: There is any error during the process
            that impedes the VM to powerwash.
        """

    @abc.abstractmethod
    def powerbtn(self):
        """Triggers a power button event on the VM.

        Awakes a suspended device or does nothing if the device is not
        suspended.

        Raises:
            DeviceHostInteractionError: There is any error while triggering
            the power button event.
        """
