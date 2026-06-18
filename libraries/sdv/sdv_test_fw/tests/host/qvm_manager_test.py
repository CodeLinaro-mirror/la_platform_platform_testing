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

import unittest
from unittest import mock

from sdv_test_fw.device import sdv_info
from sdv_test_fw.host import qvm_manager
from sdv_test_fw.session import qnx_session


class QvmStatusTest(unittest.TestCase):

    def test_from_str_valid(self):
        self.assertEqual(
            qvm_manager.QvmStatus.from_str("running"),
            qvm_manager.QvmStatus.RUNNING,
        )
        self.assertEqual(
            qvm_manager.QvmStatus.from_str("suspended"),
            qvm_manager.QvmStatus.SUSPENDED,
        )
        self.assertEqual(
            qvm_manager.QvmStatus.from_str("not available"),
            qvm_manager.QvmStatus.NOT_AVAILABLE,
        )

    def test_from_str_invalid_state_returns_unknown(self):
        self.assertEqual(
            qvm_manager.QvmStatus.from_str("invalid_state_123"),
            qvm_manager.QvmStatus.UNKNOWN,
        )


class QvmTest(unittest.TestCase):

    def setUp(self):
        self.qvm = qvm_manager.Qvm(name="sdv-1", dev_file="/dev/ttyp6")

    def test_qvm_properties(self):
        self.assertEqual(self.qvm.name, "sdv-1")
        self.assertEqual(self.qvm.dev_file, "/dev/ttyp6")
        self.assertIsNone(self.qvm.pid)
        self.assertEqual(
            self.qvm.config_path, "/guests/android/sdv-1/sdv-1.conf"
        )
        self.assertEqual(self.qvm.daemon_label, "powerbtn-daemon-sdv-1")

    def test_store_current_pid(self):
        self.assertIsNone(self.qvm.pid)
        self.qvm.store_current_pid("5678")
        self.assertEqual(self.qvm.pid, "5678")


class QvmManagerTest(unittest.TestCase):
    """Tests for the QvmManager class."""

    def setUp(self):
        self.hypervisor_ip = "192.168.1.1"
        patcher = mock.patch(
            "sdv_test_fw.host.qvm_manager.qnx_session.QnxSession", autospec=True
        )
        self.mock_qnx_session_class = patcher.start()
        self.addCleanup(patcher.stop)

    def test_init_initializes_qnx_session_correctly(self):
        """Verifies the QnxSession is created with the correct parameters."""
        qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=True)
        self.mock_qnx_session_class.assert_called_once_with("192.168.1.1", True)

    def test_init_registers_supported_vms(self):
        """Verifies the internal VM dictionary is populated correctly."""
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        # Verify VM is registered by calling a public method on it.
        # It shouldn't raise QvmManagerError("VM ... is not registered.")
        pid = manager.get_stored_vm_pid(sdv_info.QVM_CORE_1)
        self.assertIsNone(pid)

    def test_unregistered_vm_raises_error(self):
        """Verifies calling public methods with an unknown VM name raises an error."""
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "VM unknown-vm is not registered."
        ):
            manager.get_stored_vm_pid("unknown-vm")

    def test_update_vm_pid_stores_pid_when_found(self):
        """Verifies that the VM's PID is updated when found and returned."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "12345"

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        pid = manager.update_vm_pid(sdv_info.QVM_CORE_1)

        self.assertEqual(pid, "12345")
        self.assertEqual(
            manager.get_stored_vm_pid(sdv_info.QVM_CORE_1), "12345"
        )

    def test_update_vm_pid_raises_error_when_vm_not_running(self):
        """Verifies an error is raised when the VM process is not running on the host."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = None

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        # Verify the specific error message string
        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "VM sdv-1 is not running."
        ):
            manager.update_vm_pid(sdv_info.QVM_CORE_1)

    def test_connect_calls_qnx_host_connect(self):
        """Verifies connect() calls the underlying session's connect method."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.connect()
        mock_qnx_session.connect.assert_called_once()

    def test_connect_failure_raises_qvm_manager_error(self):
        """Verifies connect() raises QvmManagerError on SSH failure."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.connect.side_effect = qnx_session.QnxSessionError(
            "Connection failed"
        )
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "Failed to connect to QNX host."
        ):
            manager.connect()

    def test_disconnect_calls_qnx_host_disconnect(self):
        """Verifies disconnect() calls the underlying session's disconnect method."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.disconnect()
        mock_qnx_session.disconnect.assert_called_once()

    def test_prepare_vm_sends_commands_to_session(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "12345"
        mock_qnx_session.process_is_running.return_value = False

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        manager.prepare_vm(sdv_info.QVM_CORE_1)

        mock_qnx_session.get_pid_filtered_by_pattern.assert_called_once()
        mock_qnx_session.process_is_running.assert_called_once_with(
            pattern="powerbtn-daemon-sdv-1"
        )
        mock_qnx_session.send_command.assert_called_once()
        self.assertIn(
            "powerbtn-daemon", mock_qnx_session.send_command.call_args[0][0]
        )

    def test_prepare_vm_skips_sending_command_if_daemon_already_running(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "12345"
        # Simulate daemon is already running
        mock_qnx_session.process_is_running.return_value = True

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        manager.prepare_vm(sdv_info.QVM_CORE_1)

        # It should check if running, but NOT send the start command
        mock_qnx_session.process_is_running.assert_called_once_with(
            pattern="powerbtn-daemon-sdv-1"
        )
        mock_qnx_session.send_command.assert_not_called()

    def test_get_current_vm_pid_returns_pid(self):
        """Verifies get_current_vm_pid queries the host directly and returns the value."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "54321"

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        pid = manager.get_current_vm_pid(sdv_info.QVM_CORE_1)

        self.assertEqual(pid, "54321")
        mock_qnx_session.get_pid_filtered_by_pattern.assert_called_once_with(
            process_name="qvm", pattern=sdv_info.QVM_CORE_1
        )

    def test_get_stored_vm_pid_returns_pid_from_qvm_object(self):
        """Verifies get_stored_vm_pid returns the cached PID."""
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "987654"

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.update_vm_pid(sdv_info.QVM_CORE_1)

        pid = manager.get_stored_vm_pid(sdv_info.QVM_CORE_1)
        self.assertEqual(pid, "987654")

    def test_get_device_enable_powerbtn_cmd_returns_formatted_cmd(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.send_command.return_value = "0xABC12345"
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        cmd = manager.get_device_enable_powerbtn_cmd(sdv_info.QVM_CORE_1)

        expected = (
            "echo enabled > "
            "/sys/devices/platform/vdevs/ABC12345.uart/tty/ttyAMA0/power/wakeup"
        )
        self.assertEqual(cmd, expected)
        mock_qnx_session.send_command.assert_called_once()

    def test_get_device_enable_powerbtn_cmd_raises_error_on_ssh_failure(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.send_command.side_effect = qnx_session.QnxSessionError(
            "SSH failure"
        )
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "Failed to send command to QNX"
        ):
            manager.get_device_enable_powerbtn_cmd(sdv_info.QVM_CORE_1)

    def test_powerbtn_calls_send_command(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.powerbtn(sdv_info.QVM_CORE_1)

        mock_qnx_session.send_command.assert_called_once_with(
            "echo >> /dev/ttyp6", 5, False
        )

    def test_powerbtn_raises_error_on_ssh_failure(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.send_command.side_effect = qnx_session.QnxSessionError(
            "SSH failure"
        )
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError,
            "Failed to press power button for sdv-1",
        ):
            manager.powerbtn(sdv_info.QVM_CORE_1)

    def test_get_vm_status_returns_running(self):
        mock_qnx_session = self.mock_qnx_session_class.return_value
        mock_qnx_session.send_command.return_value = "running"
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        status = manager.get_vm_status(sdv_info.QVM_CORE_1)

        self.assertEqual(status, qvm_manager.QvmStatus.RUNNING)

        expected_cmd = (
            "[ -e /dev/qvm/sdv-1/env ] && { cat /dev/qvm/sdv-1/env | grep"
            " 'last_known_ip' | awk 'NR > 1 { if ($5 != \"0\") exit 1 }' &&"
            " echo 'suspended' || echo 'running'; } || echo 'not available'"
        )
        mock_qnx_session.send_command.assert_called_once_with(
            expected_cmd, 5, True
        )


if __name__ == "__main__":
    unittest.main()
