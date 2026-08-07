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

from pwm import pwm_test_case
from sdv_test_fw.pwm import power_management_ivi


class PowerManagementIviTest(
    pwm_test_case.PwmTestCase,
    pwm_test_case.PwmCommonCancelTestsMixin,
    pwm_test_case.PwmCommonSuspendToRamTestsMixin,
    pwm_test_case.PwmCommonRecoveryTestsMixin,
):

    def setUp(self) -> None:
        super().setUp()
        self.pwm = power_management_ivi.PowerManagementIvi(
            self.mock_dhi, self.mock_adb, self.mock_info
        )

    def test_implementation_info(self) -> None:
        """Verifies the implementation info returns correct value."""
        self.assertEqual(self.pwm.implementation_info, 'PowerManagementIvi')

    def test_not_implemented_methods_raise_error(self) -> None:
        """Verifies abstract methods raise NotImplementedError initially."""
        methods = [
            'prepare_to_suspend_to_disk',
            'suspend_to_disk',
            'resume_from_disk',
            'prepare_to_power_off',
            'power_off',
            'power_on',
        ]

        self.assert_not_implemented_methods(
            methods,
            'PowerManagementIvi',
        )


if __name__ == '__main__':
    unittest.main()
