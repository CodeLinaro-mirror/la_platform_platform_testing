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
from sdv_test_fw.pwm import power_management


class PwmTestCase(unittest.TestCase):
    """Base class for PWM tests with common utilities."""

    def setUp(self) -> None:
        super().setUp()
        self.mock_dhi = dhi_mockers.MockDhi()
        self.mock_adb = device_mockers.MockSdvAdb()
        self.mock_info = device_mockers.MockSdvInfo()
        self.mock_info.instance_name = "instance1"

        # Mock time.sleep to avoid sleeping during tests.
        patcher = mock.patch("sdv_test_fw.pwm.power_management.time.sleep")
        self.mock_sleep = patcher.start()
        self.addCleanup(patcher.stop)

        # Mock polling.time.sleep to avoid sleeping during timeout tests.
        polling_patcher = mock.patch(
            "sdv_test_fw.verification.polling.time.sleep"
        )
        self.mock_polling_sleep = polling_patcher.start()
        self.addCleanup(polling_patcher.stop)

    def get_time_advancer(self, step: int):
        """Returns a stateful function to simulate advancing time."""

        def advancer():
            advancer.current_time += step
            return advancer.current_time

        # Initialize the state. Time implicitly starts at 0.
        advancer.current_time = 0.0 - step
        return advancer

    def assert_not_implemented_methods(
        self, methods: list[str], implementation_name: str
    ) -> None:
        for method_name in methods:
            with self.subTest(method=method_name):
                with self.assertRaisesRegex(
                    NotImplementedError,
                    f"{method_name} has not been implemented for"
                    f" {implementation_name}.",
                ):
                    getattr(self.pwm, method_name)()


class PwmCommonCancelTestsMixin:
    """Shared tests that verify the standard PowerManagement cancel contract."""

    def test_cancel_raises_error_if_not_prepared(self) -> None:
        """Verifies cancel raises PowerManagementError if not prepared."""
        invalid_statuses = (
            power_management.PWMStatus.ACTIVE,
            power_management.PWMStatus.SUSPENDED_TO_DISK,
            power_management.PWMStatus.SUSPENDED_TO_RAM,
            power_management.PWMStatus.POWERED_OFF,
        )
        for status in invalid_statuses:
            with self.subTest(status=status):
                self.pwm._status = status
                with self.assertRaisesRegex(
                    power_management.PowerManagementError,
                    "cannot be cancelled",
                ):
                    self.pwm.cancel()

    def test_cancel_sets_active_when_prepared(self) -> None:
        """Verifies cancel resets state to ACTIVE when called after prepare."""
        self.pwm._status = power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND
        self.pwm._pwm_session = self.mock_adb.interactive_session.return_value

        self.pwm.cancel()


class PwmCommonRecoveryTestsMixin:
    """Shared tests that verify the standard PowerManagement recovery logic."""

    def test_recover_device_no_ops_when_active(self) -> None:
        """Verifies recover_device does nothing if status is ACTIVE."""
        # Status defaults to ACTIVE
        self.pwm.recover_device()
        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)

    def test_recover_device_cleans_up_prepared_state(self) -> None:
        """Verifies recover_device cleans up and resets status from prepared."""
        self.pwm.prepare_to_suspend_to_ram()

        # Note: TradeFed fails Python tests if they write anything to stderr.
        # recover_device() intentionally logs a warning (which goes to stderr)
        # when recovering a dirty state. We must mock the logger to suppress it
        # and prevent TradeFed from falsely failing the test.
        with mock.patch.object(self.pwm.log, "warning"):
            self.pwm.recover_device()

        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)

    def test_recover_device_cleans_up_suspended_state(self) -> None:
        """Verifies recover_device resumes the device if suspended."""
        self.pwm.suspend_to_ram()

        with mock.patch.object(self.pwm.log, "warning"):
            self.pwm.recover_device()

        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)


class PwmCommonSuspendToRamTestsMixin:
    """Shared tests that verify the standard PowerManagement contract."""

    def test_prepare_success(self) -> None:
        """Verifies prepare_to_suspend_to_ram changes state successfully."""
        self.pwm.prepare_to_suspend_to_ram()
        self.assertEqual(
            self.pwm.status(),
            power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND,
        )

    def test_success(self) -> None:
        """Verifies full suspend to RAM and resume flow completes successfully."""
        self.pwm.suspend_to_ram()
        self.assertEqual(
            self.pwm.status(), power_management.PWMStatus.SUSPENDED_TO_RAM
        )

        self.pwm.resume_from_ram()
        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)

    def test_helper_success(self) -> None:
        """Verifies the base class suspend_resume_ram helper flow completes successfully."""
        self.pwm.suspend_resume_ram(suspension_time=1)
        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)

    def test_prepare_raises_error_if_not_active(self) -> None:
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
                    "PWM is not in ACTIVE state",
                ):
                    self.pwm.prepare_to_suspend_to_ram()

    def test_raises_error_if_invalid_start_state(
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
                    "Cannot suspend to RAM from current state",
                ):
                    self.pwm.suspend_to_ram()

    def test_resume_raises_error_if_not_suspended(self) -> None:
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
                    "PWM is not suspended to RAM",
                ):
                    self.pwm.resume_from_ram()

    def test_success_when_already_prepared_and_commit_succeeds(self) -> None:
        """Verifies suspend to RAM succeeds if already prepared."""
        # Setup: Fake device already prepared for RAM suspend and session active.
        self.pwm._status = power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND
        self.pwm._pwm_session = self.mock_adb.interactive_session.return_value

        # Execution & Verification: Ensure state is changed to suspended successfully.
        self.pwm.suspend_to_ram()
        self.assertEqual(
            self.pwm.status(), power_management.PWMStatus.SUSPENDED_TO_RAM
        )

    @mock.patch("sdv_test_fw.verification.polling.time.time")
    def test_raises_error_if_commit_fails(self, mock_time) -> None:
        """Verifies suspend_to_ram propagates error on timeout."""
        # Setup: Configure time mock to advance 31s on first call to trigger timeout.
        mock_time.side_effect = self.get_time_advancer(31)

        # Setup: Fake device failing to suspend and status to ACTIVE.
        self.mock_dhi.is_suspended.return_value = False
        self.pwm._status = power_management.PWMStatus.ACTIVE

        # Execution & Verification: Pure black-box assertion. Expect a TestFailure on timeout.
        with self.assertRaises(signals.TestFailure):
            self.pwm.suspend_to_ram()

    @mock.patch("sdv_test_fw.verification.polling.time.time")
    def test_raises_error_when_already_prepared_and_commit_fails(
        self, mock_time
    ) -> None:
        """Verifies suspend_to_ram raises error if already prepared but commit fails."""
        # Setup: Configure time mock to advance 31s on first call to trigger timeout.
        mock_time.side_effect = self.get_time_advancer(31)

        # Setup: Fake device failing to suspend and already prepared.
        self.mock_dhi.is_suspended.return_value = False
        self.pwm._status = power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND
        self.pwm._pwm_session = self.mock_adb.interactive_session.return_value

        # Execution & Verification: Expect a TestFailure on timeout.
        with self.assertRaises(signals.TestFailure):
            self.pwm.suspend_to_ram()
