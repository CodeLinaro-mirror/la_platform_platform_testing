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

from sdv_test_fw.device import sdv_property


class SdvPropertyTests(unittest.TestCase):

    def setUp(self):
        super().setUp()
        self.mock_device = mock.MagicMock()
        self.sdv_prop = sdv_property.SdvProperty(self.mock_device)

    def test_get_property_value_present(self):
        self.mock_device.adb.getprop.return_value = "some_value"
        result = self.sdv_prop.get(sdv_property.SdvDeviceProperty.INSTANCE_NAME)
        self.assertEqual(result, "some_value")
        self.mock_device.adb.getprop.assert_called_once_with(
            "ro.boot.sdv.instance_name"
        )

    def test_get_property_value_empty(self):
        self.mock_device.adb.getprop.return_value = None
        result = self.sdv_prop.get(sdv_property.SdvDeviceProperty.INSTANCE_NAME)
        self.assertEqual(result, "")

    def test_set_property_success(self):
        self.mock_device.adb.getprop.return_value = "new_value"
        self.sdv_prop.set(
            sdv_property.SdvDeviceProperty.AUTHZ_ENABLE, "new_value"
        )
        self.mock_device.adb.shell.assert_called_once_with(
            "setprop sdv.authz.enable new_value"
        )

    def test_set_property_raises_error_on_none_value(self):
        with self.assertRaisesRegex(Exception, "Value should not be None"):
            self.sdv_prop.set(sdv_property.SdvDeviceProperty.AUTHZ_ENABLE, None)

    def test_set_property_raises_error_when_verification_fails(self):
        self.mock_device.adb.getprop.return_value = "old_value"
        with self.assertRaisesRegex(Exception, "value did not set correctly"):
            self.sdv_prop.set(
                sdv_property.SdvDeviceProperty.AUTHZ_ENABLE, "new_value"
            )

    def test_set_property_clears_on_empty_string(self):
        self.sdv_prop.set(sdv_property.SdvDeviceProperty.AUTHZ_ENABLE, "")
        self.mock_device.adb.shell.assert_called_once_with(
            'setprop sdv.authz.enable ""'
        )

    def test_clear_property(self):
        self.sdv_prop.clear(sdv_property.SdvDeviceProperty.AUTHZ_ENABLE)
        self.mock_device.adb.shell.assert_called_once_with(
            'setprop sdv.authz.enable ""'
        )


if __name__ == "__main__":
    unittest.main()
