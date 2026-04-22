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

"""Verification logic for hardware suspend/resume baseline tests.

This class encapsulates the verification steps used across both single and
multi-VM test scenarios. It is intended to be used exclusively by the
`sdv_baseline_hw_suspend_resume_*vm_test.py` test suites to ensure consistent
validation behavior.
"""

import logging
import time
from mobly import asserts
from mobly import signals
from mobly.controllers.android_device_lib import adb
import sdv_baseline_hw_suspend_resume_mixin as hw_suspend_resume
from sdv_test_fw.host import qvm_manager


class SdvBaselineHwSuspendResumeTestVerification:
    VERIFY_CONNECTION_TEXT = "Connection works"

    def connect_to_qvm_manager(self):
        """Connects to the QVM manager.

        Initializes the QvmManager using the device info from device1 and
        establishes a connection to the hypervisor.
        """
        # QVM Manager is common for all VMs. We use device1 as it always
        # exists independently of the number of VMs the test requires.
        self.qvm_manager = qvm_manager.QvmManager(
            device_info=self.sdv_device1.info, is_local_run=self.is_local_run()
        )
        self.qvm_manager.connect()

    def disconnect_qvm_manager(self):
        """Disconnects from the QVM manager.

        Safely closes the connection to the hypervisor if the QvmManager
        was successfully initialized.
        """
        # If the test failed during setup because it is not possible to reach
        # the device, qvm_manager is not initialized and does not exist.
        if hasattr(self, "qvm_manager"):
            self.qvm_manager.disconnect()

    def log_vm_info(self, device) -> str | None:
        """Log VM status and QVM pid for debugging.

        Args:
            device: The device to debug.

        Returns:
            qvm_pid: PID of the qvm process
        """
        guest_name = device.info.qvm_guest_name

        status = self._device_status(device)
        logging.info("VM %s status: %s", guest_name, status)

        qvm_pid = self.qvm_manager.get_current_vm_pid(guest_name)
        logging.info("VM %s qvm process pid: %s", guest_name, qvm_pid)

        return qvm_pid

    def infra_error_if_device_is_not_responsive(self, device):
        """Raises error if the device is not responsive.

        Checks connectivity to the device via ADB. If the device is offline or
        the shell is unreachable, we cannot proceed with the test and an infra
        error is raised.

        Args:
            device: The device to check.

        Raises:
            ControllerError: An infrastructure issue impedes reaching the
              device.
        """
        # TODO(crisguerrero): Create subclass of ControllerError in the
        # framework to identify the infra errors where the device is not
        # reachable.
        try:
            device.adb().wait_for_device_online(timeout=30)
        except adb.AdbTimeoutError:
            # We check if the VM is running to distinguish between the case
            # where the device is offline vs the VM is not running at all.
            # Log the device status for helping with debugging.
            qvm_pid = self.log_vm_info(device)
            if qvm_pid is None:
                guest_name = device.info.qvm_guest_name
                raise signals.ControllerError(
                    f"VM {guest_name} not running during setup,"
                    " not possible to start test"
                )

            raise signals.ControllerError(
                "Device not online during setup, not possible to start test"
            )

        if not device.adb().is_shell_reachable():
            self.log_vm_info(device)
            raise signals.ControllerError(
                "Device not reachable through adb during setup, not possible to"
                " start test"
            )

    def verify_host_connection(self):
        """Verifies the connection to the QNX hypervisor.

        Since the QNX connection is shared across all VMs, this verification
        is independent of specific device configurations.
        """
        # _send_to_qnx is not supposed to be accessed from tests as QvmManager
        # handles all interactions to manage the VMs. We call it to verify
        # overall behavior.
        output_last_line = self.qvm_manager._send_to_qnx(
            command=f"echo {self.VERIFY_CONNECTION_TEXT}",
            output_last_line_only=True,
        )

        logging.info(f"Verification echo output: {output_last_line}")
        asserts.assert_equal(output_last_line, self.VERIFY_CONNECTION_TEXT)

    def verify_powerbtn_daemon_is_running_in_host(self, device):
        """Verifies fake powerbtn daemon is running

        Verifies that the daemon that allows to fake powerbtn is running in the
        QNX hypervisor.

        Args:
            device: The device to check.
        """
        # _get_vm and _is_fake_powerbtn_daemon_running are not supposed to be
        # accessed from tests as QvmManager handles all interactions to manage
        # the VMs. We call it to verify overall behavior.
        qvm = self.qvm_manager._get_vm(device.info.qvm_guest_name)
        asserts.assert_true(
            self.qvm_manager._is_fake_powerbtn_daemon_running(qvm),
            f"Daemon to wake up {device.info.qvm_guest_name} is not running",
        )

    def verify_device_is_responsive(self, device):
        """Verifies that the device is responsive.

        Checks if the device is reported as running by the hypervisor and
        verifies ADB responsiveness by executing a simple echo command.

        Args:
            device: The SDV device.
        """
        asserts.assert_true(
            self._device_is_running(device),
            f"VM {device.info.qvm_guest_name} is not running",
        )

        command = f'echo "{self.VERIFY_CONNECTION_TEXT}"'
        output = device.adb().execute_shell_command(command)
        asserts.assert_equal(output, self.VERIFY_CONNECTION_TEXT)

    def verify_device_suspend_resume(self, device, pwm_session, idle_seconds):
        """Verifies the suspend and resume flow for a specific VM.

        Executes the suspend-to-RAM sequence, waits for the specified idle time,
        and then triggers the resume sequence.

        Args:
            device: The device being tested.
            pwm_session: The open session for power management.
            idle_seconds: The duration in seconds to wait while the device is
              suspended.
        """
        self.pwm_suspend_to_ram(pwm_session, device)

        logging.info(f"Do nothing for {idle_seconds} seconds.")
        time.sleep(idle_seconds)
        logging.info(f"{idle_seconds} seconds passed.")

        self.pwm_resume(pwm_session, device)
