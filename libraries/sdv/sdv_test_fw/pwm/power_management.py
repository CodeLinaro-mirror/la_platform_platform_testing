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
from sdv_test_fw.verification import polling


class PowerManagementError(signals.ControllerError):
    """Base exception for all Power Management (PWM) errors."""

    pass


class PWMStatus(enum.Enum):
    """The states a device can be in regarding power management.

    PowerManagement manages these states internally, as the methods function
    synchronously and follow a sequential execution model.
    """

    ACTIVE = "Device is fully awake and responsive."
    PREPARED_FOR_RAM_SUSPEND = (
        "Prepared for RAM suspend; final sleep command not yet issued."
    )
    PREPARED_FOR_DISK_SUSPEND = (
        "Prepared for hibernation; final sleep command not yet issued."
    )
    PREPARED_FOR_POWER_OFF = (
        "Prepared for full shutdown; final power-off command not yet issued."
    )
    SUSPENDED_TO_DISK = "Device is hibernated to disk and unresponsive."
    SUSPENDED_TO_RAM = "Device is suspended to RAM and unresponsive."
    POWERED_OFF = "Device is completely shut down and unresponsive."


class PwmLoggerAdapter(logging.LoggerAdapter):
    """Adds [PWM|instance_name] prefix to all log messages."""

    def process(self, msg, kwargs):
        instance_name = self.extra.get("instance_name")
        return f"[PWM|{instance_name}] {msg}", kwargs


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

        # Timestamp captured right before initiating a power state change.
        # Used as a filter in logcat queries (-t '{timestamp}') to ensure we only
        # verify logs generated during the current operation and ignore stale ones.
        self._init_process_timestamp = None

        self.log = PwmLoggerAdapter(
            logging.getLogger(__name__),
            {"instance_name": self._info.instance_name},
        )

    # --------------------------------------------------------------------------
    # Base Properties and Methods
    # --------------------------------------------------------------------------

    def _not_implemented_error(self, name: str) -> None:
        """Raises NotImplementedError with information about the method."""
        raise NotImplementedError(
            f"{name} has not been implemented for {self.implementation_info}."
            " Please make sure you are running the test in the right"
            " environment"
        )

    def setup(self) -> None:
        """Sets up the required components for power management."""
        self.log.info("Setting up power management.")

        # Performs the one-time VM setup required before executing Power Management actions
        self._dhi.prepare()

    def recover_device(self) -> None:
        """Recovers the device OS if left in a dirty state after a test abort.

        This acts as the PWM recovery layer.

        If a test crashes in the middle of a suspension flow, this will trigger
        the appropriate lifecycle completion methods to clean up the
        PowerManager state natively.
        """
        if self._status == PWMStatus.ACTIVE:
            return

        self.log.warning(
            "PWM left in dirty state (%s). Executing state"
            " recovery to restore device for subsequent tests.",
            self._status.name,
        )

        try:
            if self._status == PWMStatus.PREPARED_FOR_RAM_SUSPEND:
                self.cancel()
            elif self._status == PWMStatus.SUSPENDED_TO_RAM:
                self.resume_from_ram()
            else:
                raise PowerManagementError(
                    f"No specific recovery path for {self._status.name}. "
                    "Cannot safely proceed with subsequent tests."
                )
        except Exception as e:
            self.log.error("State recovery failed: %s", e)
            raise signals.TestAbortClass(
                "Device left in an unrecoverable power state. Aborting test"
                f" suite: {e}"
            ) from e

        self.log.info("Device successfully recovered to ACTIVE state.")

    def status(self) -> PWMStatus:
        """Retrieves the power management state of the device based on the internal test library.

        Returns:
            PWMStatus: The current internal state, as tracked by the framework.
        """
        return self._status

    # --------------------------------------------------------------------------
    # Suspend / Resume RAM
    # --------------------------------------------------------------------------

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

    def suspend_to_ram(self) -> None:
        """Suspends the device to RAM.

        This method automatically executes the required preparation steps
        prior to issuing the final suspend command. It is allowed to be called
        from the following states:

        * ACTIVE: The device will be automatically prepared and then suspended.
        * PREPARED_FOR_RAM_SUSPEND: The preparation phase will be skipped and
          the device will just commit the suspend. This is intended for tests
          that explicitly call `prepare_to_suspend_to_ram()` to perform custom
          validations during the preparation window before suspending.

        Calling from any other state raises an error.

        Raises:
            mobly.signals.TestFailure: If the device does not enter the
              suspended state within the timeout.
            PowerManagementError: If PWM is not ACTIVE or in the
              PREPARED_FOR_RAM_SUSPEND state.
        """
        self.log.info("Suspending to RAM.")

        if self._status == PWMStatus.ACTIVE:
            self.prepare_to_suspend_to_ram()

        if self._status != PWMStatus.PREPARED_FOR_RAM_SUSPEND:
            raise PowerManagementError(
                "Cannot suspend to RAM from current state. Current status:"
                f" {self._status.name}"
            )

        self._commit_suspend_to_ram()

        # Waiting for the device to suspend before carrying out any other
        # action is vital to avoid unexpected behavior and ensure reliability in
        # suspend and resume testing.
        self.log.info("Waiting for device to suspend.")
        polling.wait_for_true(
            self._dhi.is_suspended,
            timeout=30,
            assert_msg="VM did not suspend",
        )

        self._status = PWMStatus.SUSPENDED_TO_RAM
        self.log.info("Suspended successfully.")

    def resume_from_ram(self) -> None:
        """Resumes a suspended device from RAM.

        Raises:
            device_host_interaction.DeviceHostInteractionError: If waking up
              the device fails, or a silent restart is detected.
            PowerManagementError: If PWM is not in the SUSPENDED_TO_RAM state.
        """
        self.log.info("Waking up from host.")

        if self._status != PWMStatus.SUSPENDED_TO_RAM:
            raise PowerManagementError(
                "PWM is not suspended to RAM. Current status:"
                f" {self._status.name}"
            )

        self._dhi.powerbtn()
        self._finalize_resume_from_ram()

        self._status = PWMStatus.ACTIVE

        # Required to detect if the VM restarted silently during suspend/resume
        # cycle. See b/484317350 for more information.
        self._dhi.verify_no_silent_restart()

        self.log.info("Resumed successfully.")

    # --------------------------------------------------------------------------
    # Suspend / Resume Disk
    # --------------------------------------------------------------------------

    def suspend_resume_disk(self, suspension_time: int = 0) -> None:
        """Suspends to disk, waits, and resumes.

        Args:
            suspension_time: The time to wait in seconds before resuming.
        """
        self.suspend_to_disk()
        if suspension_time > 0:
            time.sleep(suspension_time)
        self.resume_from_disk()

    def suspend_to_disk(self) -> None:
        """Suspends the device to disk."""
        self._not_implemented_error("suspend_to_disk")

    def resume_from_disk(self) -> None:
        """Resumes a suspended device from disk."""
        self._not_implemented_error("resume_from_disk")

    # --------------------------------------------------------------------------
    # Power Off / On
    # --------------------------------------------------------------------------

    def power_off_on(self, suspension_time: int = 0) -> None:
        """Powers off, waits, and powers back on.

        Args:
            suspension_time: The time to wait in seconds before powering on.
        """
        self.power_off()
        if suspension_time > 0:
            time.sleep(suspension_time)
        self.power_on()

    def power_off(self) -> None:
        """Powers off the device."""
        self._not_implemented_error("power_off")

    def power_on(self) -> None:
        """Powers on the device."""
        self._not_implemented_error("power_on")

    # --------------------------------------------------------------------------
    # Subclass Contract
    # --------------------------------------------------------------------------

    @property
    @abc.abstractmethod
    def implementation_info(self) -> str:
        """String with information about the implementation class."""

    @abc.abstractmethod
    def cancel(self) -> None:
        """Cancels any Power Management preparation."""
        pass

    @abc.abstractmethod
    def prepare_to_suspend_to_ram(self) -> None:
        """Prepares the device to suspend to RAM.

        Raises:
            mobly.signals.TestFailure: If the device fails to acknowledge the
              preparation commands.
            device_host_interaction.DeviceHostInteractionError: If the restart
              checkpoint fails.
            PowerManagementError: If PWM is not in the ACTIVE state
        """
        pass

    @abc.abstractmethod
    def _commit_suspend_to_ram(self) -> None:
        """Executes the platform-specific commit action for suspending to RAM."""
        pass

    @abc.abstractmethod
    def _finalize_resume_from_ram(self) -> None:
        """Executes the platform-specific finalization action after waking from RAM."""
        pass

    @abc.abstractmethod
    def prepare_to_suspend_to_disk(self) -> None:
        """Prepares the device to suspend to disk."""
        pass

    @abc.abstractmethod
    def _commit_suspend_to_disk(self) -> None:
        """Executes the platform-specific commit action for suspending to disk."""
        pass

    @abc.abstractmethod
    def _finalize_resume_from_disk(self) -> None:
        """Executes the platform-specific finalization action after waking from disk."""
        pass

    @abc.abstractmethod
    def prepare_to_power_off(self) -> None:
        """Prepares the device to power-off."""
        pass

    @abc.abstractmethod
    def _commit_power_off(self) -> None:
        """Executes the platform-specific commit action for powering off."""
        pass

    @abc.abstractmethod
    def _finalize_power_on(self) -> None:
        """Executes the platform-specific finalization action after powering on."""
        pass
