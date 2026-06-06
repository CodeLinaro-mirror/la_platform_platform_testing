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

import pexpect
from pexpect import pxssh
from sdv_test_fw.session import ssh_session


class SshSessionTest(unittest.TestCase):

    def setUp(self):
        self.ip = "192.168.1.100"
        self.port = 22
        self.username = "root"
        self.password = "password123"
        self.ssh_session = ssh_session.SshSession(
            self.ip, self.port, self.username, self.password
        )

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_connect_success(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance

        self.ssh_session.connect()

        mock_pxssh_class.assert_called_once()
        mock_pxssh_instance.login.assert_called_once_with(
            self.ip,
            port=self.port,
            username=self.username,
            password=self.password,
        )
        self.assertEqual(self.ssh_session._session, mock_pxssh_instance)

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_connect_failure(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_instance.login.side_effect = pxssh.ExceptionPxssh(
            "Login Failed"
        )
        mock_pxssh_class.return_value = mock_pxssh_instance

        with self.assertRaisesRegex(
            ssh_session.SshSessionError, "pxssh failed on login: Login Failed"
        ):
            self.ssh_session.connect()

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_disconnect(self, mock_pxssh_class):
        # Disconnecting an unconnected session should not raise errors
        self.ssh_session.disconnect()

        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance
        self.ssh_session.connect()

        self.ssh_session.disconnect()

        mock_pxssh_instance.logout.assert_called_once()
        self.assertIsNone(self.ssh_session._session)

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_is_connected(self, mock_pxssh_class):
        self.assertFalse(self.ssh_session.is_connected)

        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance
        self.ssh_session.connect()

        mock_pxssh_instance.isalive.return_value = True
        self.assertTrue(self.ssh_session.is_connected)

        mock_pxssh_instance.isalive.return_value = False
        self.assertFalse(self.ssh_session.is_connected)

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_context_manager(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance

        with ssh_session.SshSession(
            self.ip, self.port, self.username, self.password
        ) as session:
            mock_pxssh_instance.login.assert_called_once()
            self.assertEqual(session._session, mock_pxssh_instance)

        mock_pxssh_instance.logout.assert_called_once()
        self.assertIsNone(session._session)

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_destructor_calls_disconnect(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance

        session = ssh_session.SshSession(
            self.ip, self.port, self.username, self.password
        )
        session.connect()

        # Manually trigger destruction to verify cleanup
        del session

        mock_pxssh_instance.logout.assert_called_once()

    def test_send_command_without_connect_raises_error(self):
        with self.assertRaisesRegex(
            ssh_session.SshSessionError, "SSH session is not connected"
        ):
            self.ssh_session.send_command("ls -la")

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_send_command_success_returns_list(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance
        self.ssh_session.connect()

        mock_pxssh_instance.before = b"line1\nline2\nline3"

        output = self.ssh_session.send_command("echo test", timeout=10)

        mock_pxssh_instance.sendline.assert_called_once_with("echo test")
        mock_pxssh_instance.prompt.assert_called_once_with(timeout=10)
        self.assertEqual(output, ["line1", "line2", "line3"])

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_send_command_success_returns_last_line(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_class.return_value = mock_pxssh_instance
        self.ssh_session.connect()

        mock_pxssh_instance.before = b"line1\nline2\nlast_line"
        output = self.ssh_session.send_command(
            "echo test", output_last_line_only=True
        )
        self.assertEqual(output, "last_line")

    @mock.patch("sdv_test_fw.session.ssh_session.pxssh.pxssh")
    def test_send_command_timeout_raises_error(self, mock_pxssh_class):
        mock_pxssh_instance = mock.MagicMock()
        mock_pxssh_instance.prompt.side_effect = pexpect.TIMEOUT("timeout")
        mock_pxssh_class.return_value = mock_pxssh_instance
        self.ssh_session.connect()

        with self.assertRaisesRegex(
            ssh_session.SshSessionError,
            "Command 'sleep 100' timed out after 5 seconds.",
        ):
            self.ssh_session.send_command("sleep 100")


if __name__ == "__main__":
    unittest.main()
