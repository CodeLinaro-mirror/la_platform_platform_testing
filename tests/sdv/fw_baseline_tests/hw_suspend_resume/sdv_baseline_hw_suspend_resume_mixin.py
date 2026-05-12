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
from typing import List

from mobly import asserts
import pexpect
from sdv_test_fw.dhi import host_manager_factory
from sdv_test_fw.host import qvm_manager
from sdv_test_fw.verification import polling


class SdvBaselineHwSuspendResumeMixin:
    # ==========================================================================
    # Helpers
    # ==========================================================================

    def _get_qvm_manager(self):
        # Requires DHI preparation in setup_class, which takes care of
        # initializing the host manager, common to all VMs. The framework
        # ensures using QvmManager for HW and handles the connection and
        # disconnection. Therefore, we only need to retrieve it to access
        # qvm_manager functionality.
        return host_manager_factory.get_host_manager()

    # ==========================================================================
    # VPM Commands
    # ==========================================================================

    VEPSM_POWER_STATE = "vepsm power-state {vpm_action}"
    VEPSM_POWER_STATE_OUTPUT = (
        "Received power-state-report from VPM {vpm_status} , reason"
        " HOST_REQUESTED"
    )

    # ==========================================================================
    # Device Status Verification
    # ==========================================================================

    def _device_status(self, device):
        host_manager = self._get_qvm_manager()
        return host_manager.get_vm_status(device.info.qvm_guest_name)

    def _device_is_suspended(self, device):
        return self._device_status(device) == qvm_manager.QvmStatus.SUSPENDED

    def _device_is_running(self, device):
        return self._device_status(device) == qvm_manager.QvmStatus.RUNNING

    # ==========================================================================
    # Power Management
    # ==========================================================================

    def pwm_suspend_to_ram(self, pwm_session, device):
        guest_name = device.info.qvm_guest_name
        logging.info("Suspend %s VM using Power Management", guest_name)

        # To ensure the verification of suspend resume is reliable, we update
        # the pid of the running VM to verify it does not change after resumed.
        host_manager = self._get_qvm_manager()
        host_manager.update_vm_pid(guest_name)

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
        result = polling.wait_for_true(
            self._device_is_suspended,
            device,
            timeout=30,
            assert_msg=f"VM {guest_name} did not suspend",
        )

        logging.info("VM %s suspended successfully", guest_name)

    def pwm_resume(self, pwm_session, device):
        guest_name = device.info.qvm_guest_name
        logging.info("Waking up VM %s from host.", guest_name)

        host_manager = self._get_qvm_manager()
        host_manager.powerbtn(guest_name)

        logging.info("Waiting for VM %s to wake up.", guest_name)
        result = polling.wait_for_true(
            self._device_is_running,
            device,
            timeout=30,
            assert_msg=f"{guest_name} did not resume",
        )

        try:
            pwm_session.expect_outputs([
                self.VEPSM_POWER_STATE_OUTPUT.format(
                    vpm_status="SUSPEND_TO_RAM_EXIT"
                )
            ])
        except pexpect.EOF:
            # Extended idle periods of the suspended device may cause the PWM
            # session to disconnect, resulting in a `pexpect.EOF` when reading
            # the output. Since the device has already been verified as
            # online/running, we treat this as a non-fatal issue. We log the
            # disconnection to aid in debugging potential side effects
            # and restart the interactive session so it is available if needed.
            logging.debug(
                "PWM session for VM %s was disconnected while the device was"
                " suspended. It was not possible to verify power-state-report"
                " log after resuming.",
                guest_name,
            )
            pwm_session.reconnect()

        logging.info(
            f"Verify VM has not been silently restarted to ensure the"
            f" reliability of test"
        )
        current_pid = host_manager.get_current_vm_pid(guest_name)
        stored_pid = host_manager.get_stored_vm_pid(guest_name)
        asserts.assert_equal(
            current_pid,
            stored_pid,
            msg=(
                f"VM {guest_name} restarted silently during the"
                " test, so suspend resume cycle cannot be validated. See"
                " b/484317350"
            ),
        )

        logging.info("VM %s resumed successfully", guest_name)
