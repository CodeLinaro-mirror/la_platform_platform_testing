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
from sdv_test_fw.pwm import power_management
from sdv_test_fw.verification import polling


class PowerManagementSdv(power_management.PowerManagement):
    """Power Management implementation for SDV targets."""

    VEPSM_POWER_STATE = "vepsm power-state {vpm_action}"
    # TODO(b/531804906): Support negative testing and TIMEOUT reason natively.
    VEPSM_POWER_STATE_OUTPUT = (
        "Received power-state-report from VPM {vpm_status} , reason"
        " HOST_REQUESTED"
    )

    def __init__(
        self,
        dhi: device_host_interaction.DeviceHostInteraction,
        adb: sdv_adb.SdvAdb,
        device_info: sdv_info.SdvInfo,
    ) -> None:
        """Initializes the SDV Power Management implementation.

        Args:
            dhi: The DeviceHostInteraction object used to interact with the
              host.
            adb: The SdvAdb object used to interact with the device.
            device_info: The SdvInfo object containing device details.
        """
        super().__init__(dhi, adb, device_info)
        self._pwm_session = None

    @property
    def implementation_info(self) -> str:
        """String with information about the implementation class."""
        return "PowerManagementSdv"

    def _open_pwm_session(self) -> None:
        """Opens a new interactive session for PWM commands."""
        if self._pwm_session is not None:
            self.log.warning(
                "An existing PWM session was found. Closing it before opening a"
                " new one."
            )
            self._close_pwm_session()

        self._pwm_session = self._adb.interactive_session(label="PWM")

    def _close_pwm_session(self) -> None:
        """Closes the current interactive PWM session."""
        if self._pwm_session is None:
            self.log.warning(
                "Attempted to close PWM session, but no session is currently"
                " open."
            )
            return

        self._pwm_session.close()
        self._pwm_session = None

    def prepare_to_suspend_to_ram(self) -> None:
        self.log.info("Preparing for RAM suspend.")

        if self._status != power_management.PWMStatus.ACTIVE:
            raise power_management.PowerManagementError(
                "PWM is not in ACTIVE state. Current status:"
                f" {self._status.name}"
            )

        self._open_pwm_session()

        # To ensure the verification of suspend resume is reliable, we update
        # the restart checkpoint to verify it does not change after resumed.
        # See b/484317350 for more information.
        self._dhi.checkpoint_no_silent_restart()

        self._pwm_session.send_command_and_wait_for_outputs(
            self.VEPSM_POWER_STATE.format(vpm_action="power-on"),
            [self.VEPSM_POWER_STATE_OUTPUT.format(vpm_status="ON")],
        )
        self._pwm_session.send_command_and_wait_for_outputs(
            self.VEPSM_POWER_STATE.format(vpm_action="prepare ram"),
            [
                self.VEPSM_POWER_STATE_OUTPUT.format(
                    vpm_status="SUSPEND_TO_RAM_ENTER"
                ),
                self.VEPSM_POWER_STATE_OUTPUT.format(
                    vpm_status="WAIT_FOR_FINISH"
                ),
            ],
        )

        self._status = power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND
        self.log.info("Prepared successfully for RAM Suspend.")

    def suspend_to_ram(self) -> None:
        self.log.info("Suspending to RAM.")

        if self._status == power_management.PWMStatus.ACTIVE:
            self.prepare_to_suspend_to_ram()

        if self._status != power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND:
            raise power_management.PowerManagementError(
                "Cannot suspend to RAM from current state. Current status:"
                f" {self._status.name}"
            )

        # The command is expected to hang the session as the device will
        # suspend.
        self._pwm_session.send_command(
            self.VEPSM_POWER_STATE.format(vpm_action="finish ram")
        )

        # Waiting for the device to suspend before carrying out any other
        # action is vital to avoid unexpected behavior and ensure reliability in
        # suspend and resume testing.
        self.log.info("Waiting for device to suspend.")
        polling.wait_for_true(
            self._dhi.is_suspended,
            timeout=30,
            assert_msg="VM did not suspend",
        )

        self._status = power_management.PWMStatus.SUSPENDED_TO_RAM
        self.log.info("Suspended successfully.")

    def resume_from_ram(self) -> None:
        self.log.info("Waking up from host.")

        if self._status != power_management.PWMStatus.SUSPENDED_TO_RAM:
            raise power_management.PowerManagementError(
                "PWM is not suspended to RAM. Current status:"
                f" {self._status.name}"
            )

        self._dhi.powerbtn()
        self._status = power_management.PWMStatus.ACTIVE

        resume_output = self.VEPSM_POWER_STATE_OUTPUT.format(
            vpm_status="SUSPEND_TO_RAM_EXIT"
        )
        if not self._pwm_session.match_outputs([resume_output]):
            # Extended idle periods of the suspended device may cause the PWM
            # session to disconnect or timeout. Since the device has already
            # been verified as online/running, we treat this as a non-fatal
            # issue. We log a warning to aid in debugging potential side
            # effects and restart the interactive session so it is available.
            self.log.warning(
                "PWM session was disconnected or timed out while the"
                " device was suspended. It was not possible to"
                " verify power-state-report log after resuming."
            )

        self._close_pwm_session()

        # Required to detect if the VM restarted silently during suspend/resume
        # cycle. See b/484317350 for more information.
        self._dhi.verify_no_silent_restart()

        self.log.info("Resumed successfully.")

    # Not implemented methods must raise an error to ensure they are not used.
    # Move methods up once supported.

    def prepare_to_power_off(self) -> None:
        # TODO(b/505352921): Support power-off and power-on on SDV.
        self._not_implemented_error("prepare_to_power_off")

    def cancel(self) -> None:
        # TODO(b/528248265): Support canceling power management preparation.
        self._not_implemented_error("cancel")

    def power_off(self) -> None:
        # TODO(b/505352921): Support power-off and power-on on SDV.
        self._not_implemented_error("power_off")

    def power_on(self) -> None:
        # TODO(b/505352921): Support power-off and power-on on SDV.
        self._not_implemented_error("power_on")

    # The following methods are not supported on this platform.
    def prepare_to_suspend_to_disk(self) -> None:
        self._not_implemented_error("prepare_to_suspend_to_disk")

    def suspend_to_disk(self) -> None:
        self._not_implemented_error("suspend_to_disk")

    def resume_from_disk(self) -> None:
        self._not_implemented_error("resume_from_disk")
