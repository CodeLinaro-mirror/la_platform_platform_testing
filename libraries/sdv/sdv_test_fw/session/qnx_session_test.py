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

from sdv_test_fw.session import qnx_session
from sdv_test_fw.session import ssh_session


class QnxSessionTest(unittest.TestCase):

    def setUp(self):
        self.ip = "192.168.1.100"

    def test_init_local_run(self):
        session = qnx_session.QnxSession(self.ip, is_local_run=True)
        self.assertEqual(session._ip, "192.168.1.100")
        self.assertEqual(session._port, 12222)
        self.assertEqual(session._username, "root")
        self.assertEqual(session._password, "root")
        self.assertEqual(session.log.extra.get("extra_label"), "QNX")

    def test_init_lab_run(self):
        session = qnx_session.QnxSession(self.ip, is_local_run=False)
        self.assertEqual(session._ip, "192.168.1.100")
        self.assertEqual(session._port, 22)
        self.assertEqual(session._username, "root")
        self.assertEqual(session._password, "root")
        self.assertEqual(session.log.extra.get("extra_label"), "QNX")

    def test_filter_process_info_rows(self):
        session = qnx_session.QnxSession(self.ip)
        raw_output = [
            "  pid Arguments",
            "200732 dummy_proc /path/to/dummy1.conf",
            "  ",
            "not_a_pid something",
            "200734 dummy_proc /path/to/dummy2.conf",
        ]
        expected = [
            "200732 dummy_proc /path/to/dummy1.conf",
            "200734 dummy_proc /path/to/dummy2.conf",
        ]
        self.assertEqual(
            session._filter_process_info_rows(raw_output), expected
        )

    @mock.patch("sdv_test_fw.session.ssh_session.SshSession.send_command")
    def test_send_command_raises_qnx_session_error(
        self, mock_base_send_command
    ):
        session = qnx_session.QnxSession(self.ip)
        mock_base_send_command.side_effect = ssh_session.SshSessionError(
            "Base error"
        )

        with self.assertRaisesRegex(
            qnx_session.QnxSessionError, "Command failed in QNX: Base error"
        ):
            session.send_command("dummy_command")

        mock_base_send_command.assert_called_once_with(
            "dummy_command", 5, False
        )

    @mock.patch.object(qnx_session.QnxSession, "send_command")
    def test_get_processes_info_by_name_success(self, mock_send_command):
        session = qnx_session.QnxSession(self.ip)
        mock_send_command.return_value = [
            "200732 dummy_proc /path/to/dummy1.conf"
        ]

        result = session.get_processes_info_by_name("dummy_proc")
        mock_send_command.assert_called_once_with("pidin -p dummy_proc -f aA")
        self.assertEqual(result, ["200732 dummy_proc /path/to/dummy1.conf"])

    @mock.patch.object(qnx_session.QnxSession, "send_command")
    def test_get_processes_info_by_name_empty(self, mock_send_command):
        session = qnx_session.QnxSession(self.ip)
        self.assertEqual(session.get_processes_info_by_name(""), [])
        mock_send_command.assert_not_called()

    @mock.patch.object(qnx_session.QnxSession, "send_command")
    def test_get_processes_info_by_pattern_success(self, mock_send_command):
        session = qnx_session.QnxSession(self.ip)
        mock_send_command.return_value = [
            "200732 dummy_proc /path/to/dummy1.conf"
        ]

        result = session.get_processes_info_by_pattern("dummy1.conf")
        mock_send_command.assert_called_once_with(
            "pidin -f aA | grep [d]ummy1.conf"
        )
        self.assertEqual(result, ["200732 dummy_proc /path/to/dummy1.conf"])

    @mock.patch.object(qnx_session.QnxSession, "send_command")
    def test_get_processes_info_by_pattern_empty(self, mock_send_command):
        session = qnx_session.QnxSession(self.ip)
        self.assertEqual(session.get_processes_info_by_pattern(""), [])
        mock_send_command.assert_not_called()

    @mock.patch.object(qnx_session.QnxSession, "get_processes_info_by_pattern")
    def test_get_pids_with_pattern(self, mock_by_pattern):
        session = qnx_session.QnxSession(self.ip)
        mock_by_pattern.return_value = ["5678 proc_pattern"]

        self.assertEqual(session.get_pids(pattern="pat"), ["5678"])
        mock_by_pattern.assert_called_once_with("pat")

    @mock.patch.object(qnx_session.QnxSession, "get_processes_info_by_name")
    def test_get_pids_with_process_name(self, mock_by_name):
        session = qnx_session.QnxSession(self.ip)
        mock_by_name.return_value = ["1234 proc_name"]

        self.assertEqual(session.get_pids(process_name="proc"), ["1234"])
        mock_by_name.assert_called_once_with("proc")

    def test_get_pids_with_no_arguments(self):
        session = qnx_session.QnxSession(self.ip)
        with self.assertRaisesRegex(
            qnx_session.QnxSessionError,
            "Expected process_name or pattern not provided.",
        ):
            session.get_pids()

    def test_get_pids_with_both_arguments_raises_error(self):
        session = qnx_session.QnxSession(self.ip)
        with self.assertRaisesRegex(
            qnx_session.QnxSessionError,
            "Only process_name or pattern should be provided.",
        ):
            session.get_pids(process_name="proc", pattern="pat")

    @mock.patch.object(qnx_session.QnxSession, "get_pids")
    def test_process_is_running_true(self, mock_get_pids):
        session = qnx_session.QnxSession(self.ip)
        mock_get_pids.return_value = ["1234"]
        self.assertTrue(session.process_is_running(process_name="proc"))

    @mock.patch.object(qnx_session.QnxSession, "get_pids")
    def test_process_is_running_false(self, mock_get_pids):
        session = qnx_session.QnxSession(self.ip)
        mock_get_pids.return_value = []
        self.assertFalse(session.process_is_running(process_name="proc"))

    @mock.patch.object(qnx_session.QnxSession, "get_processes_info_by_name")
    def test_get_pid_filtered_by_pattern_found(self, mock_by_name):
        session = qnx_session.QnxSession(self.ip)
        mock_by_name.return_value = [
            "200732 dummy_proc /path/to/dummy1.conf",
            "200734 dummy_proc /path/to/dummy2.conf",
        ]

        pid = session.get_pid_filtered_by_pattern("dummy_proc", "dummy2")
        self.assertEqual(pid, "200734")
        mock_by_name.assert_called_once_with("dummy_proc")

    @mock.patch.object(qnx_session.QnxSession, "get_processes_info_by_name")
    def test_get_pid_filtered_by_pattern_not_found(self, mock_by_name):
        session = qnx_session.QnxSession(self.ip)
        mock_by_name.return_value = [
            "200732 dummy_proc /path/to/dummy1.conf",
        ]

        pid = session.get_pid_filtered_by_pattern("dummy_proc", "missing")
        self.assertIsNone(pid)
        mock_by_name.assert_called_once_with("dummy_proc")


if __name__ == "__main__":
    unittest.main()
