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

from mobly.controllers.android_device_lib.adb import AdbError
from mockers import device_mockers
from sdv_test_fw.device import sdv_adb


class BaseSdvAdbTest(unittest.TestCase):
    """Base class providing a standard SdvAdb test fixture."""

    def setUp(self):
        self.android_device_mock = device_mockers.MockAndroidDevice()
        self.adb = sdv_adb.SdvAdb(self.android_device_mock)


class SdvAdbInitializationTest(BaseSdvAdbTest):
    """Tests for SdvAdb initialization."""

    def test_initialization(self):
        """Tests that SdvAdb integrates the AndroidDevice natively."""
        # Proving initialization succeeded through public API behavior
        self.assertEqual(
            self.adb.get_device_serial(), device_mockers.DEFAULT_MOCK_SERIAL
        )
        self.assertIsNotNone(self.adb.prop)


class SdvAdbCommandExecutionTest(BaseSdvAdbTest):
    """Tests for SdvAdb shell command execution logic."""

    def _mock_shell_error(self, cmd="echo test"):
        """Helper to simulate an AdbError during shell execution."""
        error = AdbError(cmd, b"", b"error", 1)
        self.android_device_mock.adb.shell.side_effect = error

    def test_execute_shell_command_success(self):
        """Tests successful shell command execution."""
        self.android_device_mock.adb.shell.return_value = b"success output\n"

        result = self.adb.execute_shell_command("echo test")

        self.android_device_mock.adb.shell.assert_called_once_with(
            "echo test", timeout=None
        )
        self.assertEqual(result, "success output")

    def test_execute_shell_command_with_timeout(self):
        """Tests shell command execution with a specific timeout."""
        self.android_device_mock.adb.shell.return_value = b"success output\n"

        result = self.adb.execute_shell_command("echo test", timeout=15)

        self.android_device_mock.adb.shell.assert_called_once_with(
            "echo test", timeout=15
        )
        self.assertEqual(result, "success output")

    def test_execute_shell_command_adb_error_raised(self):
        """Tests that Exception is raised when raise_exception is True."""
        self._mock_shell_error()

        with self.assertRaises(Exception) as cm:
            self.adb.execute_shell_command("echo test", raise_exception=True)

        self.assertIn("Failed to execute shell command", str(cm.exception))

    def test_execute_shell_command_adb_error_ignored(self):
        """Tests that AdbError is ignored and empty string is returned when raise_exception is False."""
        self._mock_shell_error()

        result = self.adb.execute_shell_command(
            "echo test", raise_exception=False
        )

        self.assertEqual(result, "")


class SdvAdbPropertyExtractionTest(BaseSdvAdbTest):
    """Tests for SdvAdb property and extraction logic."""

    def test_get_device_serial(self):
        """Tests getting the device serial."""
        self.assertEqual(
            self.adb.get_device_serial(), device_mockers.DEFAULT_MOCK_SERIAL
        )

    def test_getprop(self):
        """Tests the getprop wrapper."""
        result = self.adb.getprop("ro.build.version")

        self.assertEqual(result, device_mockers.DEFAULT_MOCK_BUILD_VERSION)


if __name__ == "__main__":
    unittest.main()
