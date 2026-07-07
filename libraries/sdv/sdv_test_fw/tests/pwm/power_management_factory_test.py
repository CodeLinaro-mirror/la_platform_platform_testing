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

from mockers import device_mockers
from mockers import dhi_mockers
from sdv_test_fw.pwm import power_management
from sdv_test_fw.pwm import power_management_factory
from sdv_test_fw.pwm import power_management_ivi
from sdv_test_fw.pwm import power_management_sdv


class PowerManagementFactoryTest(unittest.TestCase):

    def setUp(self) -> None:
        self.mock_dhi = dhi_mockers.MockDhi()
        self.mock_adb = device_mockers.MockSdvAdb()
        self.mock_info = device_mockers.MockSdvInfo()

    def test_create_sdv_controller(self) -> None:
        """Verifies factory creates SDV controller for SDV targets."""
        self.mock_info.is_sdv = True
        self.mock_info.is_ivi = False
        pwm = power_management_factory.create_power_management_controller(
            self.mock_dhi, self.mock_adb, self.mock_info
        )
        self.assertIsInstance(pwm, power_management_sdv.PowerManagementSdv)

    def test_create_ivi_controller(self) -> None:
        """Verifies factory creates IVI controller for IVI targets."""
        self.mock_info.is_sdv = False
        self.mock_info.is_ivi = True
        pwm = power_management_factory.create_power_management_controller(
            self.mock_dhi, self.mock_adb, self.mock_info
        )
        self.assertIsInstance(pwm, power_management_ivi.PowerManagementIvi)

    def test_create_unknown_controller_raises_error(self) -> None:
        """Verifies factory raises error for unknown architecture."""
        self.mock_info.is_sdv = False
        self.mock_info.is_ivi = False
        with self.assertRaisesRegex(
            power_management.PowerManagementError,
            "Unknown device architecture for Power Management.",
        ):
            power_management_factory.create_power_management_controller(
                self.mock_dhi, self.mock_adb, self.mock_info
            )


if __name__ == "__main__":
    unittest.main()
