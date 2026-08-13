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
from sdv_test_fw.pwm import power_management
from sdv_test_fw.pwm import power_management_sdv


class PowerManagementSdvTest(
    pwm_test_case.PwmTestCase,
    pwm_test_case.PwmCommonCancelTestsMixin,
    pwm_test_case.PwmCommonSuspendToRamTestsMixin,
    pwm_test_case.PwmCommonRecoveryTestsMixin,
):

    def setUp(self) -> None:
        super().setUp()
        self.pwm = power_management_sdv.PowerManagementSdv(
            self.mock_dhi, self.mock_adb, self.mock_info
        )

    def test_implementation_info(self) -> None:
        """Verifies the implementation info returns correct value."""
        self.assertEqual(self.pwm.implementation_info, 'PowerManagementSdv')

    def test_not_implemented_methods_raise_error(self) -> None:
        """Verifies abstract methods raise NotImplementedError initially."""
        self.assert_not_implemented_methods(
            [
                'prepare_to_suspend_to_disk',
                'suspend_to_disk',
                'resume_from_disk',
                'prepare_to_power_off',
                'power_off',
                'power_on',
            ],
            'PowerManagementSdv',
        )

    def test_resume_from_ram_handles_session_disconnect(self) -> None:
        """Verifies resume_from_ram completes successfully even if session disconnects."""
        # Setup: Fake device already suspended and session active.
        self.pwm._status = power_management.PWMStatus.SUSPENDED_TO_RAM
        self.pwm._pwm_session = self.mock_adb.interactive_session.return_value

        # Setup: Inject failure by simulating session disconnect on the mocked dependency.
        self.mock_adb.interactive_session.return_value.match_outputs.return_value = (
            False
        )

        # Execution & Verification: Ensure resume completes and logs warning.
        with self.assertLogs(level='WARNING'):
            self.pwm.resume_from_ram()

        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)


if __name__ == '__main__':
    unittest.main()
