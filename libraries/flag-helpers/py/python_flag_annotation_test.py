#  Copyright (C) 2026 The Android Open Source Project
#
#  Licensed under the Apache License, Version 2.0 (the "License");
#  you may not use this file except in compliance with the License.
#  You may obtain a copy of the License at
#
#       http://www.apache.org/licenses/LICENSE-2.0
#
#  Unless required by applicable law or agreed to in writing, software
#  distributed under the License is distributed on an "AS IS" BASIS,
#  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
#  See the License for the specific language governing permissions and
#  limitations under the License.

"""Integration tests for Python flag helpers."""

from unittest import mock
from android.platform.test.flag import (
    RequiresFlagsDisabled,
    RequiresFlagsEnabled,
)
from mobly import asserts
from mobly import base_test
from mobly import test_runner


class PythonFlagAnnotationTest(base_test.BaseTestClass):

  def setup_class(self):
    # Default device attribute for flag annotations.
    self.dut = mock.MagicMock()
    self.dut2 = mock.MagicMock()

  def test_requires_rw_enabled_passes(self):
    self.dut.build_info = {
        "build_version_sdk": "36",
        "build_type": "userdebug",
    }
    # Default rw flag is disabled, override to enabled
    self.dut.adb.shell.return_value = (
        b"android.cts.flags.tests.readwrite_enabled_flag enabled - default"
        b" read-write cts"
    )

    @RequiresFlagsEnabled(["android.cts.flags.tests.readwrite_enabled_flag"])
    def dummy(self_ref):
      asserts.assert_true(True, "Passes")

    dummy(self)

  def test_requires_rw_disabled_passes(self):
    self.dut2.build_info = {
        "build_version_sdk": "36",
        "build_type": "userdebug",
    }
    # Default rw flag is disabled, override to enabled
    self.dut2.adb.shell.return_value = (
        b"android.cts.flags.tests.readwrite_disabled_flag enabled - default"
        b" read-write cts"
    )

    @RequiresFlagsEnabled(
        ["android.cts.flags.tests.readwrite_disabled_flag"], device_name="dut2"
    )
    def dummy(self_ref):
      asserts.assert_true(True, "Passes")

    dummy(self)

  def test_requires_rw_disabled_unknown_device_passes(self):
    @RequiresFlagsDisabled(
        ["android.cts.flags.tests.readwrite_disabled_flag"],
        device_name="unknown",
    )
    def dummy(self_ref):
      asserts.assert_true(True, "Passes")

    dummy(self)

  def test_requires_rw_enabled_skips_user_device_with_default_value(self):
    self.dut.build_info = {
        "build_version_sdk": "36",
        "build_type": "user",
    }
    # Default rw flag is disabled, override to enabled
    self.dut.adb.shell.return_value = (
        b"android.cts.flags.tests.readwrite_enabled_flag enabled - default"
        b" read-write cts"
    )

    @RequiresFlagsEnabled(["android.cts.flags.tests.readwrite_enabled_flag"])
    def dummy(self_ref):
      asserts.fail("Should have been skipped")

    # Skip with default flag value
    dummy(self)

  def test_requires_rw_enabled_skips_lower_sdk_with_default_value(self):
    self.dut.build_info = {
        "build_version_sdk": "35",
        "build_type": "userdebug",
    }
    # Default rw flag is disabled, override to enabled
    self.dut.adb.shell.return_value = (
        b"android.cts.flags.tests.readwrite_enabled_flag enabled - default"
        b" read-write cts"
    )

    @RequiresFlagsEnabled(["android.cts.flags.tests.readwrite_enabled_flag"])
    def dummy(self_ref):
      asserts.fail("Should have been skipped")

    # Skip with default flag value
    dummy(self)


if __name__ == "__main__":
  test_runner.main()
