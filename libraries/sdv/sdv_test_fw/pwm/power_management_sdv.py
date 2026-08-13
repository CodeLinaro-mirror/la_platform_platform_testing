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

    SDV_VPM_AGENT_LOGCAT_FILTER = "-t '{timestamp}' -s sdv_vpm_agent"
    SDV_VPM_AGENT_RESUME_SUCCESS_LOG = (
        "sdv_vpm::power_state: sdv_vpm_agent has resumed successfully"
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

    # --------------------------------------------------------------------------
    # Internal Helpers
    # --------------------------------------------------------------------------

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

    # --------------------------------------------------------------------------
    # Base Overrides
    # --------------------------------------------------------------------------

    def cancel(self) -> None:
        # The framework only supports RAM suspension.
        # TODO(b/505352921) Add cancellation for power-off preparation.
        if self._status != power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND:
            raise power_management.PowerManagementError(
                "PWM is not in the prepared state, so it cannot be cancelled. "
                f"Current status: {self._status.name}"
            )

        self.log.info("Canceling power management preparation.")

        self._pwm_session.send_command_and_wait_for_outputs(
            self.VEPSM_POWER_STATE.format(vpm_action="cancel"),
            [
                self.VEPSM_POWER_STATE_OUTPUT.format(
                    vpm_status="SHUTDOWN_CANCELLED"
                )
            ],
        )

        self._close_pwm_session()
        self._status = power_management.PWMStatus.ACTIVE
        self.log.info("Preparation canceled. Device is ACTIVE.")

    # --------------------------------------------------------------------------
    # Suspend / Resume RAM
    # --------------------------------------------------------------------------

    def prepare_to_suspend_to_ram(self) -> None:
        self.log.info("Preparing for RAM suspend.")

        if self._status != power_management.PWMStatus.ACTIVE:
            raise power_management.PowerManagementError(
                "PWM is not in ACTIVE state. Current status:"
                f" {self._status.name}"
            )

        self._init_process_timestamp = self._adb.get_current_device_timestamp()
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

    def _commit_suspend_to_ram(self) -> None:
        # The command is expected to hang the session as the device will
        # suspend.
        self._pwm_session.send_command(
            self.VEPSM_POWER_STATE.format(vpm_action="finish ram")
        )

    def _finalize_resume_from_ram(self) -> None:
        resume_output = self.VEPSM_POWER_STATE_OUTPUT.format(
            vpm_status="SUSPEND_TO_RAM_EXIT"
        )
        if not self._pwm_session.match_outputs([resume_output]):
            # Extended idle periods of the suspended device may cause the PWM
            # session to disconnect or timeout. Since the device has already
            # been verified as online/running, we treat this as a non-fatal
            # issue. We log a warning to aid in debugging potential side
            # effects.
            self.log.warning(
                "PWM session was disconnected or timed out while the"
                " device was suspended. It was not possible to"
                " verify power-state-report log after resuming."
            )

        self.log.info(
            "Verifying sdv_vpm_agent resumed successfully via logcat."
        )

        polling.wait_and_verify_expected_logs(
            self._adb,
            self.SDV_VPM_AGENT_RESUME_SUCCESS_LOG,
            logcat_args=self.SDV_VPM_AGENT_LOGCAT_FILTER.format(
                timestamp=self._init_process_timestamp
            ),
            assert_msg="sdv_vpm_agent resume log not found in logcat.",
        )

        self._close_pwm_session()

    # --------------------------------------------------------------------------
    # Power Off / On
    # --------------------------------------------------------------------------

    def prepare_to_power_off(self) -> None:
        # TODO(b/505352921): Support power-off and power-on on SDV.
        self._not_implemented_error("prepare_to_power_off")

    def _commit_power_off(self) -> None:
        # TODO(b/505352921): Support power-off and power-on on SDV.
        self._not_implemented_error("_commit_power_off")

    def _finalize_power_on(self) -> None:
        # TODO(b/505352921): Support power-off and power-on on SDV.
        self._not_implemented_error("_finalize_power_on")

    # --------------------------------------------------------------------------
    # Suspend / Resume DISK not supported on this platform.
    # --------------------------------------------------------------------------

    def prepare_to_suspend_to_disk(self) -> None:
        self._not_implemented_error("prepare_to_suspend_to_disk")

    def _commit_suspend_to_disk(self) -> None:
        self._not_implemented_error("_commit_suspend_to_disk")

    def _finalize_resume_from_disk(self) -> None:
        self._not_implemented_error("_finalize_resume_from_disk")
