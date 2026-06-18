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

from mobly import utils
from sdv_test_fw.host import cvd


class CvdProxyTest(unittest.TestCase):
    """Tests for CvdProxy."""

    def setUp(self):
        self.proxy = cvd.CvdProxy()

        patcher = mock.patch.object(utils, 'run_command')
        self.mock_run_command = patcher.start()
        # Defaults to successful execution.
        self.mock_run_command.return_value = (0, 'output', 'stderr')
        self.addCleanup(patcher.stop)

    def test_start_success(self):
        """Tests successful execution for start command."""
        self.proxy.start('1')
        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=1', 'start'], universal_newlines=True
        )

    def test_start_success_with_extra_args(self):
        """Tests successful execution for start command with extra arguments."""
        self.proxy.start('1', extra_args=['--config=auto', '--flag'])
        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=1', 'start', '--config=auto', '--flag'],
            universal_newlines=True,
        )

    def test_start_failure(self):
        """Tests execution failure handling for start command."""
        self.mock_run_command.return_value = (1, 'output', 'error')

        with self.assertRaises(cvd.CvdError) as cm:
            self.proxy.start('2')

        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=2', 'start'], universal_newlines=True
        )
        self.assertIn(
            "Command ['cvd', '--instance_name=2', 'start'] failed",
            str(cm.exception),
        )
        self.assertIn('return code 1', str(cm.exception))

    def test_stop_success(self):
        """Tests successful execution of stop command."""
        self.proxy.stop('1')
        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=1', 'stop'], universal_newlines=True
        )

    def test_restart_success(self):
        """Tests successful execution of restart command."""
        self.proxy.restart('1')
        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=1', 'restart'], universal_newlines=True
        )

    def test_powerbutton_returns_output(self):
        """Tests successful execution of powerbutton command."""
        self.proxy.powerbutton('1')
        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=1', 'powerbtn'], universal_newlines=True
        )

    def test_status_returns_output(self):
        """Tests that status returns the command output."""
        expected_output = 'status output'
        self.mock_run_command.return_value = (0, expected_output, '')

        actual_output = self.proxy.status('1')
        self.mock_run_command.assert_called_once_with(
            ['cvd', '--instance_name=1', 'status', '--print'],
            universal_newlines=True,
        )
        self.assertEqual(actual_output, expected_output)


if __name__ == '__main__':
    unittest.main()
