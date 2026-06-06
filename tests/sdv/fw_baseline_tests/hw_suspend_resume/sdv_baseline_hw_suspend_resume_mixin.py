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

"""Methods and data class for hardware suspend/resume baseline tests.

This module centralizes shared logic and data structures to avoid code
duplication between single and multiVM testing.

Usage:
    The `SdvBaselineHwSuspendResumeMixin` class is intended to be used as a
    mixin. It requires the consuming test class to also inherit from
    `SdvBaseTestClass`, as it relies on specific methods and constants provided
    by the base test environment.

Note: This file a temporary solution to validate the reliability of the
suspend/resume testing methodology for both single and multi-VM scenarios.

The plan is to integrate this logic and solution into the HW library,
addressing the limitations of the previous approach. Ultimately this logic will
be provided by the framework directly to allow seamless VPM testing.
"""

import dataclasses
import logging

from sdv_test_fw.verification import polling


class SdvBaselineHwSuspendResumeMixin:

    # ==========================================================================
    # VPM Commands
    # ==========================================================================

    VEPSM_POWER_STATE = "vepsm power-state {vpm_action}"
    VEPSM_POWER_STATE_OUTPUT = (
        "Received power-state-report from VPM {vpm_status} , reason"
        " HOST_REQUESTED"
    )

    # ==========================================================================
    # Power Management
    # ==========================================================================

    def pwm_suspend_to_ram(self, pwm_session, device):
        guest_name = device.info.qvm_guest_name
        logging.info("Suspend %s VM using Power Management", guest_name)

        # To ensure the verification of suspend resume is reliable, we update
        # the restart checkpoint to verify it does not change after resumed.
        # See b/484317350 for more information.
        device.vm.checkpoint_no_silent_restart()

        pwm_session.send_command_and_wait_for_outputs(
            self.VEPSM_POWER_STATE.format(vpm_action="power-on"),
            [self.VEPSM_POWER_STATE_OUTPUT.format(vpm_status="ON")],
        )
        pwm_session.send_command_and_wait_for_outputs(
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

        # The command is expected to hang the session as the device will
        # suspend.
        pwm_session.send_command(
            self.VEPSM_POWER_STATE.format(vpm_action="finish ram")
        )

        # Waiting for the device to suspend before carrying out any other
        # action is vital to avoid unexpected behavior and ensure reliability in
        # suspend and resume testing.
        logging.info("Waiting for VM %s to suspend", guest_name)
        polling.wait_for_true(
            device.vm.is_suspended,
            timeout=30,
            assert_msg=f"VM {guest_name} did not suspend",
        )

        logging.info("VM %s suspended successfully", guest_name)

    def pwm_resume(self, pwm_session, device):
        guest_name = device.info.qvm_guest_name
        logging.info("Waking up VM %s from host.", guest_name)

        device.vm.powerbtn()

        resume_output = self.VEPSM_POWER_STATE_OUTPUT.format(
            vpm_status="SUSPEND_TO_RAM_EXIT"
        )
        if not pwm_session.match_outputs([resume_output]):
            # Extended idle periods of the suspended device may cause the PWM
            # session to disconnect or timeout. Since the device has already
            # been verified as online/running, we treat this as a non-fatal
            # issue. We log a warning to aid in debugging potential side
            # effects and restart the interactive session so it is available.
            logging.warning(
                "PWM session for VM %s was disconnected or timed out while the"
                " device was suspended. It was not possible to"
                " verify power-state-report log after resuming.",
                guest_name,
            )
            pwm_session.reconnect()

        # Required to detect if the VM restarted silently during suspend/resume
        # cycle. See b/484317350 for more information.
        device.vm.verify_no_silent_restart()

        logging.info("VM %s resumed successfully", guest_name)
