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
from sdv_test_fw.session import ssh_session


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


@mock.patch(
    "sdv_test_fw.host.qvm_manager.qnx_session.QnxSession", autospec=True
)
class QvmManagerTest(unittest.TestCase):
    """Tests for the QvmManager class."""

    def setUp(self):
        self.hypervisor_ip = "192.168.1.1"

    def test_init_initializes_qnx_session_correctly(
        self, mock_qnx_session_class
    ):
        """Verifies the QnxSession is created with the correct parameters."""
        qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=True)
        mock_qnx_session_class.assert_called_once_with("192.168.1.1", True)

    def test_init_registers_supported_vms(self, mock_qnx_session_class):
        """Verifies the internal VM dictionary is populated correctly."""
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        self.assertIn(sdv_info.QVM_CORE_1, manager._vms)
        self.assertIn(sdv_info.QVM_CORE_2, manager._vms)

        vm1 = manager._vms[sdv_info.QVM_CORE_1]
        self.assertEqual(vm1.name, sdv_info.QVM_CORE_1)
        self.assertEqual(vm1.dev_file, "/dev/ttyp6")

    def test_get_vm_returns_registered_vm(self, mock_qnx_session_class):
        """Verifies _get_vm returns the correct Qvm object for a valid name."""
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        vm = manager._get_vm(sdv_info.QVM_CORE_1)
        self.assertEqual(vm.name, sdv_info.QVM_CORE_1)

    def test_get_vm_raises_error_for_unregistered_vm(
        self, mock_qnx_session_class
    ):
        """Verifies _get_vm raises an error for an unknown VM name."""
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "VM unknown-vm is not registered."
        ):
            manager._get_vm("unknown-vm")

    def test_update_vm_pid_stores_pid_when_found(self, mock_qnx_session_class):
        """Verifies that the VM's PID is updated when found and returned."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "12345"

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        pid = manager.update_vm_pid(sdv_info.QVM_CORE_1)

        self.assertEqual(pid, "12345")
        self.assertEqual(
            manager.get_stored_vm_pid(sdv_info.QVM_CORE_1), "12345"
        )

    def test_update_vm_pid_raises_error_when_not_found(
        self, mock_qnx_session_class
    ):
        """Verifies specific error contract when VM is missing."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = None

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        # Verify the specific error message string
        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "VM sdv-1 is not running."
        ):
            manager.update_vm_pid(sdv_info.QVM_CORE_1)

    def test_send_to_qnx_success_calls_underlying_session(
        self, mock_qnx_session_class
    ):
        """Verifies _send_to_qnx passes arguments to the session's send_command."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.send_command.return_value = "Success"
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        result = manager._send_to_qnx(
            command="test-cmd",
            timeout=10,
            output_last_line_only=True,
        )

        self.assertEqual(result, "Success")
        mock_qnx_session.send_command.assert_called_once_with(
            "test-cmd", 10, True
        )

    def test_send_to_qnx_failure_raises_qvm_manager_error(
        self, mock_qnx_session_class
    ):
        """Verifies _send_to_qnx wraps QnxSessionError in QvmManagerError."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.send_command.side_effect = qnx_session.QnxSessionError(
            "Base error"
        )
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError,
            "Failed to send command to QNX: test-cmd",
        ):
            manager._send_to_qnx("test-cmd")

    def test_send_to_qnx_failure_with_custom_msg_raises_qvm_manager_error(
        self, mock_qnx_session_class
    ):
        """Verifies _send_to_qnx uses the custom error message when provided."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.send_command.side_effect = qnx_session.QnxSessionError(
            "Base error"
        )
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "Custom error message"
        ):
            manager._send_to_qnx("test-cmd", error_msg="Custom error message")

    def test_is_fake_powerbtn_daemon_running_returns_status(
        self, mock_qnx_session_class
    ):
        """Verifies _is_fake_powerbtn_daemon_running delegates to host."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.process_is_running.return_value = True

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        qvm = manager._get_vm(sdv_info.QVM_CORE_1)

        result = manager._is_fake_powerbtn_daemon_running(qvm)

        self.assertTrue(result)
        mock_qnx_session.process_is_running.assert_called_once_with(
            pattern=qvm.daemon_label
        )

    @mock.patch.object(qvm_manager.QvmManager, "_send_to_qnx")
    @mock.patch.object(
        qvm_manager.QvmManager, "_is_fake_powerbtn_daemon_running"
    )
    def test_start_fake_powerbtn_daemon_sends_command_when_not_running(
        self, mock_is_running, mock_send_to_qnx, mock_qnx_session_class
    ):
        """Verifies the daemon start command is sent if it's not running."""
        mock_is_running.return_value = False

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        qvm = manager._get_vm(sdv_info.QVM_CORE_1)

        manager._start_fake_powerbtn_daemon(qvm)

        mock_is_running.assert_called_once_with(qvm)
        mock_send_to_qnx.assert_called_once()
        sent_command = mock_send_to_qnx.call_args.kwargs["command"]
        self.assertIn(qvm.dev_file, sent_command)
        self.assertIn(qvm.daemon_label, sent_command)

    @mock.patch.object(qvm_manager.QvmManager, "_send_to_qnx")
    @mock.patch.object(
        qvm_manager.QvmManager, "_is_fake_powerbtn_daemon_running"
    )
    def test_start_fake_powerbtn_daemon_skips_when_already_running(
        self, mock_is_running, mock_send_to_qnx, mock_qnx_session_class
    ):
        """Verifies the daemon start command is skipped if it's already running."""
        mock_is_running.return_value = True

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)
        qvm = manager._get_vm(sdv_info.QVM_CORE_1)

        manager._start_fake_powerbtn_daemon(qvm)

        mock_is_running.assert_called_once_with(qvm)
        mock_send_to_qnx.assert_not_called()

    def test_connect_calls_qnx_host_connect(self, mock_qnx_session_class):
        """Verifies connect() calls the underlying session's connect method."""
        mock_qnx_session = mock_qnx_session_class.return_value
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.connect()
        mock_qnx_session.connect.assert_called_once()

    def test_connect_failure_raises_qvm_manager_error(
        self, mock_qnx_session_class
    ):
        """Verifies connect() raises QvmManagerError on SSH failure."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.connect.side_effect = ssh_session.SshSessionError(
            "Connection failed"
        )
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        with self.assertRaisesRegex(
            qvm_manager.QvmManagerError, "Failed to connect to QNX host."
        ):
            manager.connect()

    def test_disconnect_calls_qnx_host_disconnect(self, mock_qnx_session_class):
        """Verifies disconnect() calls the underlying session's disconnect method."""
        mock_qnx_session = mock_qnx_session_class.return_value
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.disconnect()
        mock_qnx_session.disconnect.assert_called_once()

    @mock.patch.object(qvm_manager.QvmManager, "_start_fake_powerbtn_daemon")
    @mock.patch.object(qvm_manager.QvmManager, "update_vm_pid")
    @mock.patch.object(qvm_manager.QvmManager, "_get_vm")
    def test_prepare_vm_orchestrates_calls_correctly(
        self,
        mock_get_vm,
        mock_update_vm_pid,
        mock_start_daemon,
        mock_qnx_session_class,
    ):
        mock_qvm = mock.MagicMock()
        mock_get_vm.return_value = mock_qvm
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        # Use a manager mock to track call order
        order_mock = mock.Mock()
        order_mock.attach_mock(mock_update_vm_pid, "update_pid")
        order_mock.attach_mock(mock_start_daemon, "start_daemon")

        manager.prepare_vm(sdv_info.QVM_CORE_1)

        # Assert correct order of execution
        expected_calls = [
            mock.call.update_pid(sdv_info.QVM_CORE_1),
            mock.call.start_daemon(mock_qvm),
        ]
        self.assertEqual(order_mock.mock_calls, expected_calls)

    def test_get_current_vm_pid_returns_pid(self, mock_qnx_session_class):
        """Verifies get_current_vm_pid queries the host directly and returns the value."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "54321"

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        pid = manager.get_current_vm_pid(sdv_info.QVM_CORE_1)

        self.assertEqual(pid, "54321")
        mock_qnx_session.get_pid_filtered_by_pattern.assert_called_once_with(
            process_name="qvm", pattern=sdv_info.QVM_CORE_1
        )

    def test_get_stored_vm_pid_returns_pid_from_qvm_object(
        self, mock_qnx_session_class
    ):
        """Verifies get_stored_vm_pid returns the cached PID."""
        mock_qnx_session = mock_qnx_session_class.return_value
        mock_qnx_session.get_pid_filtered_by_pattern.return_value = "987654"

        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.update_vm_pid(sdv_info.QVM_CORE_1)

        pid = manager.get_stored_vm_pid(sdv_info.QVM_CORE_1)
        self.assertEqual(pid, "987654")

    @mock.patch.object(qvm_manager.QvmManager, "_send_to_qnx")
    def test_get_device_enable_powerbtn_cmd_returns_formatted_cmd(
        self, mock_send_to_qnx, mock_qnx_session_class
    ):
        mock_send_to_qnx.return_value = "0xABC12345"
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        cmd = manager.get_device_enable_powerbtn_cmd(sdv_info.QVM_CORE_1)

        expected = (
            "echo enabled > "
            "/sys/devices/platform/vdevs/ABC12345.uart/tty/ttyAMA0/power/wakeup"
        )
        self.assertEqual(cmd, expected)

    @mock.patch.object(qvm_manager.QvmManager, "_send_to_qnx")
    def test_powerbtn_calls_send_to_qnx_correctly(
        self, mock_send_to_qnx, mock_qnx_session_class
    ):
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        manager.powerbtn(sdv_info.QVM_CORE_1)

        mock_send_to_qnx.assert_called_once_with(
            command="echo >> /dev/ttyp6",
            error_msg="Failed to press power button for sdv-1",
        )

    @mock.patch.object(qvm_manager.QvmManager, "_send_to_qnx")
    def test_get_vm_status_returns_running(
        self, mock_send_to_qnx, mock_qnx_session_class
    ):
        mock_send_to_qnx.return_value = "running"
        manager = qvm_manager.QvmManager(self.hypervisor_ip, is_local_run=False)

        status = manager.get_vm_status(sdv_info.QVM_CORE_1)

        self.assertEqual(status, qvm_manager.QvmStatus.RUNNING)

        expected_cmd = (
            "[ -e /dev/qvm/sdv-1/env ] && { cat /dev/qvm/sdv-1/env | grep"
            " 'last_known_ip' | awk 'NR > 1 { if ($5 != \"0\") exit 1 }' &&"
            " echo 'suspended' || echo 'running'; } || echo 'not available'"
        )
        mock_send_to_qnx.assert_called_once_with(
            command=expected_cmd,
            output_last_line_only=True,
        )


if __name__ == "__main__":
    unittest.main()
