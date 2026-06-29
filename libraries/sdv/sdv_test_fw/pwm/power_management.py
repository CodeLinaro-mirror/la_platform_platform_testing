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
import time

from mobly import signals
from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_info
from sdv_test_fw.dhi import device_host_interaction


class PowerManagementError(signals.ControllerError):
    """Base exception for all Power Management (PWM) errors."""

    pass


class PWMStatus(enum.Enum):
    """The states a device can be in regarding power management.

    PowerManagement manages these states internally, as the methods function
    synchronously and follow a sequential execution model.
    """

    ACTIVE = 1
    PREPARED_FOR_RAM_SUSPEND = 2
    PREPARED_FOR_DISK_SUSPEND = 3
    PREPARED_FOR_POWER_OFF = 4
    SUSPENDED_TO_DISK = 5
    SUSPENDED_TO_RAM = 6
    POWERED_OFF = 7


class PwmLoggerAdapter(logging.LoggerAdapter):
    """Adds [PWM|instance_name] prefix to all log messages."""

    def process(self, msg, kwargs):
        instance_name = self.extra.get('instance_name')
        return f'[PWM|{instance_name}] {msg}', kwargs


class PowerManagement(abc.ABC):
    """Abstract base class defining the Power Management interface."""

    def __init__(
        self,
        dhi: device_host_interaction.DeviceHostInteraction,
        adb: sdv_adb.SdvAdb,
        device_info: sdv_info.SdvInfo,
    ) -> None:
        self._dhi = dhi
        self._adb = adb
        self._info = device_info
        self._status = PWMStatus.ACTIVE

        self.log = PwmLoggerAdapter(
            logging.getLogger(__name__),
            {'instance_name': self._info.instance_name},
        )

    @property
    @abc.abstractmethod
    def implementation_info(self) -> str:
        """String with information about the implementation class."""

    def _not_implemented_error(self, name: str) -> None:
        """Raises NotImplementedError with information about the method."""
        raise NotImplementedError(
            f'{name} has not been implemented for {self.implementation_info}.'
            ' Please make sure you are running the test in the right'
            ' environment'
        )

    def setup(self) -> None:
        """Sets up the required components for power management."""
        self.log.info('Setting up power management.')

        # Performs the one-time VM setup required before executing Power Management actions
        self._dhi.prepare()

    def status(self) -> PWMStatus:
        """Retrieves the current power management status of the device.

        Returns:
            PWMStatus: The standardized power management state of the device.
        """
        return self._status

    @abc.abstractmethod
    def prepare_to_suspend_to_ram(self) -> None:
        """Prepares the device to suspend to RAM.

        Raises:
            mobly.signals.TestFailure: If the device fails to acknowledge the
              preparation commands.
            device_host_interaction.DeviceHostInteractionError: If the restart
              checkpoint fails.
            PowerManagementError: If PWM is not in the ACTIVE state.
        """
        pass

    @abc.abstractmethod
    def prepare_to_suspend_to_disk(self) -> None:
        """Prepares the device to suspend to disk."""
        pass

    @abc.abstractmethod
    def prepare_to_power_off(self) -> None:
        """Prepares the device to power off."""
        pass

    @abc.abstractmethod
    def cancel(self) -> None:
        """Cancels any Power Management preparation."""
        pass

    @abc.abstractmethod
    def suspend_to_ram(self) -> None:
        """Suspends the device to RAM.

        If PWM is in the ACTIVE state, this method automatically executes
        the required preparation steps prior to issuing the final suspend
        command.

        Raises:
            mobly.signals.TestFailure: If the device does not enter the
              suspended state within the timeout.
            PowerManagementError: If PWM is not ACTIVE or in the
              PREPARED_FOR_RAM_SUSPEND state.
        """
        pass

    @abc.abstractmethod
    def resume_from_ram(self) -> None:
        """Resumes a suspended device from RAM.

        Raises:
            device_host_interaction.DeviceHostInteractionError: If waking up
              the device fails, or a silent restart is detected.
            PowerManagementError: If PWM is not in the SUSPENDED_TO_RAM
              state.
        """
        pass

    @abc.abstractmethod
    def suspend_to_disk(self) -> None:
        """Suspends the device to disk."""
        pass

    @abc.abstractmethod
    def resume_from_disk(self) -> None:
        """Resumes a suspended device from disk."""
        pass

    @abc.abstractmethod
    def power_off(self) -> None:
        """Powers off the device."""
        pass

    @abc.abstractmethod
    def power_on(self) -> None:
        """Powers on the device."""
        pass

    def suspend_resume_ram(self, suspension_time: int = 0) -> None:
        """Suspends to RAM, waits, and resumes.

        Args:
            suspension_time: The time to wait in seconds before resuming.

        Raises:
            mobly.signals.TestFailure: If the device fails to suspend or resume.
        """
        self.suspend_to_ram()
        if suspension_time > 0:
            time.sleep(suspension_time)
        self.resume_from_ram()

    def suspend_resume_disk(self, suspension_time: int = 0) -> None:
        """Suspends to disk, waits, and resumes.

        Args:
            suspension_time: The time to wait in seconds before resuming.
        """
        self.suspend_to_disk()
        if suspension_time > 0:
            time.sleep(suspension_time)
        self.resume_from_disk()

    def power_off_on(self, suspension_time: int = 0) -> None:
        """Powers off, waits, and powers back on.

        Args:
            suspension_time: The time to wait in seconds before powering on.
        """
        self.power_off()
        if suspension_time > 0:
            time.sleep(suspension_time)
        self.power_on()
