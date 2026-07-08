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

from mobly import signals
from mockers import device_mockers
from mockers import dhi_mockers
from pwm import pwm_test_case
from sdv_test_fw.pwm import power_management
from sdv_test_fw.pwm import power_management_sdv


class PowerManagementSdvTest(pwm_test_case.PwmTestCase):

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
                'cancel',
                'prepare_to_suspend_to_disk',
                'suspend_to_disk',
                'resume_from_disk',
                'prepare_to_power_off',
                'power_off',
                'power_on',
            ],
            'PowerManagementSdv',
        )

    def test_prepare_to_suspend_to_ram_success(self) -> None:
        """Verifies prepare_to_suspend_to_ram changes state successfully."""
        self.pwm.prepare_to_suspend_to_ram()
        self.assertEqual(
            self.pwm.status(),
            power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND,
        )

    def test_suspend_resume_ram_success(self) -> None:
        """Verifies full suspend to RAM and resume flow completes successfully."""
        self.pwm.suspend_to_ram()
        self.assertEqual(
            self.pwm.status(), power_management.PWMStatus.SUSPENDED_TO_RAM
        )

        self.pwm.resume_from_ram()
        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)

    def test_suspend_to_ram_success_when_already_prepared(self) -> None:
        """Verifies suspend to RAM succeeds if already prepared."""
        # Setup: Fake device already prepared for RAM suspend and session active.
        self.pwm._status = power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND
        self.pwm._pwm_session = self.mock_adb.interactive_session.return_value

        # Execution & Verification: Ensure state is changed to suspended successfully.
        self.pwm.suspend_to_ram()
        self.assertEqual(
            self.pwm.status(), power_management.PWMStatus.SUSPENDED_TO_RAM
        )

    def test_suspend_resume_ram_helper_success(self) -> None:
        """Verifies the base class suspend_resume_ram helper flow completes successfully."""
        self.pwm.suspend_resume_ram(suspension_time=1)
        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)

    def test_prepare_to_suspend_to_ram_raises_error_if_not_active(self) -> None:
        """Verifies prepare raises error if device is not ACTIVE."""
        invalid_statuses = (
            power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND,
            power_management.PWMStatus.PREPARED_FOR_DISK_SUSPEND,
            power_management.PWMStatus.PREPARED_FOR_POWER_OFF,
            power_management.PWMStatus.SUSPENDED_TO_DISK,
            power_management.PWMStatus.SUSPENDED_TO_RAM,
            power_management.PWMStatus.POWERED_OFF,
        )
        for status in invalid_statuses:
            with self.subTest(status=status):
                self.pwm._status = status
                with self.assertRaisesRegex(
                    power_management.PowerManagementError,
                    'PWM is not in ACTIVE state',
                ):
                    self.pwm.prepare_to_suspend_to_ram()

    def test_suspend_to_ram_raises_error_if_invalid_state(
        self,
    ) -> None:
        """Verifies suspend raises error if device is in an invalid state."""
        invalid_statuses = (
            power_management.PWMStatus.PREPARED_FOR_DISK_SUSPEND,
            power_management.PWMStatus.PREPARED_FOR_POWER_OFF,
            power_management.PWMStatus.SUSPENDED_TO_DISK,
            power_management.PWMStatus.SUSPENDED_TO_RAM,
            power_management.PWMStatus.POWERED_OFF,
        )
        for status in invalid_statuses:
            with self.subTest(status=status):
                self.pwm._status = status
                with self.assertRaisesRegex(
                    power_management.PowerManagementError,
                    'Cannot suspend to RAM from current state',
                ):
                    self.pwm.suspend_to_ram()

    def test_resume_from_ram_raises_error_if_not_suspended(self) -> None:
        """Verifies resume raises error if device is not suspended."""
        invalid_statuses = (
            power_management.PWMStatus.ACTIVE,
            power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND,
            power_management.PWMStatus.PREPARED_FOR_DISK_SUSPEND,
            power_management.PWMStatus.PREPARED_FOR_POWER_OFF,
            power_management.PWMStatus.SUSPENDED_TO_DISK,
            power_management.PWMStatus.POWERED_OFF,
        )
        for status in invalid_statuses:
            with self.subTest(status=status):
                self.pwm._status = status
                with self.assertRaisesRegex(
                    power_management.PowerManagementError,
                    'PWM is not suspended to RAM',
                ):
                    self.pwm.resume_from_ram()

    @mock.patch('sdv_test_fw.verification.polling.time.time')
    @mock.patch('sdv_test_fw.verification.polling.time.sleep')
    def test_suspend_to_ram_raises_error_if_device_fails_to_suspend(
        self, mock_sleep, mock_time
    ) -> None:
        """Verifies suspend_to_ram propagates error on timeout and preserves state."""
        # Setup: Configure time mock to advance 31s on first call to trigger timeout.
        mock_time.side_effect = self.get_time_advancer(31)

        # Setup: Fake device failing to suspend and status to ACTIVE.
        self.mock_dhi.is_suspended.return_value = False
        self.pwm._status = power_management.PWMStatus.ACTIVE

        # Execution & Verification: Ensure timeout exception is raised and status changed.
        with self.assertRaisesRegex(signals.TestFailure, 'VM did not suspend'):
            self.pwm.suspend_to_ram()

        self.assertEqual(
            self.pwm.status(),
            power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND,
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
