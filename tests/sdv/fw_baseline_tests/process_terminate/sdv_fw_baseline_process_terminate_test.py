# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

"""Baseline test to verify reliable subprocess termination on SDV devices."""

import logging
from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.verification import polling


class SdvFWBaselineProcessTerminateTest(sdv_base_test.SdvBaseTestClass):
    """Verifies that adb subprocesses are correctly terminated on the device."""

    def setup_class(self):
        """Sets up the device for testing."""
        super().setup_class()
        self.sdv_device = self.get_device("device1")

    # Verify all captured PIDs are gone
    def _all_pids_terminated(self, pids):
        active_pids = (
            self.sdv_device.adb().execute_shell_command("ps -A -o PID").split()
        )
        return all(pid not in active_pids for pid in pids)

    def test_terminate_single_process_by_pid(self):
        """Verifies termination by tracking all associated remote PIDs."""
        subprocess_name = "pid_verify_proc"
        unique_cmd = "sleep 999888"

        self.sdv_device.adb().execute_shell_command_in_subprocess(
            subprocess_name, unique_cmd
        )

        # Capture ALL PIDs associated with the command
        pids = (
            self.sdv_device.adb()
            .execute_shell_command(f"pgrep -f '{unique_cmd}'")
            .strip()
            .split()
        )
        asserts.assert_true(
            len(pids) > 0,
            f"Failed to capture any PIDs for command '{unique_cmd}'",
        )
        for pid in pids:
            asserts.assert_true(pid.isdigit(), f"Captured invalid PID: {pid}")
        logging.info(
            f"Captured remote PIDs {pids} for subprocess '{subprocess_name}'"
        )

        self.sdv_device.adb().terminate_subprocess(subprocess_name)

        # Verify ALL captured PIDs are purged from the device
        polling.wait_for_true(
            self._all_pids_terminated,
            pids,
            timeout=5,
            assert_msg=(
                f"One or more PIDs {pids} (associated with '{unique_cmd}')"
                " survived termination."
            ),
        )

    def test_terminate_single_chain_process_by_pid(self):
        """Verifies termination by tracking all associated remote PIDs."""
        subprocess_name = "pid_verify_proc"
        unique_cmd = "echo test && sleep 999888"

        self.sdv_device.adb().execute_shell_command_in_subprocess(
            subprocess_name, unique_cmd
        )

        # Capture ALL PIDs associated with the command
        pids = (
            self.sdv_device.adb()
            .execute_shell_command(f"pgrep -f '{unique_cmd}'")
            .strip()
            .split()
        )
        asserts.assert_true(
            len(pids) > 0,
            f"Failed to capture any PIDs for command '{unique_cmd}'",
        )
        for pid in pids:
            asserts.assert_true(pid.isdigit(), f"Captured invalid PID: {pid}")
        logging.info(
            f"Captured remote PIDs {pids} for subprocess '{subprocess_name}'"
        )

        self.sdv_device.adb().terminate_subprocess(subprocess_name)

        polling.wait_for_true(
            self._all_pids_terminated,
            pids,
            timeout=5,
            assert_msg=(
                f"One or more PIDs {pids} (associated with '{unique_cmd}')"
                " survived termination."
            ),
        )

    def test_terminate_all_subprocesses_by_pid(self):
        """Verifies bulk termination by tracking multiple PIDs."""
        names = ["proc_a", "proc_b"]
        cmds = ["sleep 999771", "sleep 999772"]
        pids = []

        # Start multiple processes and save their PIDs
        for name, cmd in zip(names, cmds):
            self.sdv_device.adb().execute_shell_command_in_subprocess(name, cmd)
            pid = (
                self.sdv_device.adb()
                .execute_shell_command(f"pgrep -f '{cmd}'")
                .split()
            )
            asserts.assert_true(len(pid) > 0, f"Could not find PID for {cmd}")
            pids.extend(pid)

        self.sdv_device.adb().terminate_all_subprocesses()

        polling.wait_for_true(
            self._all_pids_terminated,
            pids,
            timeout=5,
            assert_msg=(
                f"One or more PIDs {pids} survived terminate_all_subprocesses."
            ),
        )

    def test_duplicate_name_prevention(self):
        """Verifies the framework prevents starting a process with an active name."""
        name = "active_name"
        self.sdv_device.adb().execute_shell_command_in_subprocess(
            name, "sleep 100"
        )

        with asserts.assert_raises(Exception):
            self.sdv_device.adb().execute_shell_command_in_subprocess(
                name, "sleep 100"
            )

        self.sdv_device.adb().terminate_subprocess(name)


if __name__ == "__main__":
    sdv_test_runner.run()
