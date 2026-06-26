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
from sdv_test_fw.pwm import power_management_sdv


class PowerManagementSdvTest(unittest.TestCase):

    def setUp(self) -> None:
        self.mock_dhi = dhi_mockers.MockDhi()
        self.mock_adb = device_mockers.MockSdvAdb()
        self.mock_info = device_mockers.MockSdvInfo()
        self.mock_info.instance_name = 'instance1'
        self.pwm = power_management_sdv.PowerManagementSdv(
            self.mock_dhi, self.mock_adb, self.mock_info
        )

    def test_implementation_info(self) -> None:
        """Verifies the implementation info returns correct value."""
        self.assertEqual(self.pwm.implementation_info, 'PowerManagementSdv')

    def test_not_implemented_methods_raise_error(self) -> None:
        """Verifies abstract methods raise NotImplementedError initially."""
        methods = [
            'setup',
            'status',
            'prepare_to_suspend_to_ram',
            'prepare_to_suspend_to_disk',
            'prepare_to_power_off',
            'cancel',
            'suspend_to_ram',
            'suspend_to_disk',
            'resume_from_ram',
            'resume_from_disk',
            'power_off',
            'power_on',
        ]

        for method in methods:
            with self.subTest(method=method):
                with self.assertRaisesRegex(
                    NotImplementedError,
                    f'{method} has not been implemented for'
                    ' PowerManagementSdv.',
                ):
                    getattr(self.pwm, method)()


if __name__ == '__main__':
    unittest.main()
