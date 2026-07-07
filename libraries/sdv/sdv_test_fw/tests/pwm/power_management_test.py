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


class PwmBaseLogicTest(unittest.TestCase):
    """Tests the shared logic in the PowerManagement base class."""

    class MockPWM(power_management.PowerManagement):
        """Minimal concrete class to allow testing of base methods."""

        def __init__(self) -> None:
            mock_info = device_mockers.MockSdvInfo()
            mock_info.instance_name = "instance1"
            super().__init__(
                dhi_mockers.MockDhi(),
                device_mockers.MockSdvAdb(),
                mock_info,
            )
            self.suspend_to_ram_called = False
            self.resume_from_ram_called = False
            self.suspend_to_disk_called = False
            self.resume_from_disk_called = False
            self.power_off_called = False
            self.power_on_called = False

        @property
        def implementation_info(self) -> str:
            return "Mock"

        def suspend_to_ram(self) -> None:
            self.suspend_to_ram_called = True

        def prepare_to_suspend_to_ram(self) -> None:
            pass

        def prepare_to_suspend_to_disk(self) -> None:
            pass

        def prepare_to_power_off(self) -> None:
            pass

        def cancel(self) -> None:
            pass

        def resume_from_ram(self) -> None:
            self.resume_from_ram_called = True

        def suspend_to_disk(self) -> None:
            self.suspend_to_disk_called = True

        def resume_from_disk(self) -> None:
            self.resume_from_disk_called = True

        def power_off(self) -> None:
            self.power_off_called = True

        def power_on(self) -> None:
            self.power_on_called = True

    def setUp(self) -> None:
        self.pwm = self.MockPWM()

    def test_not_implemented_error_formatting(self) -> None:
        """Verifies that _not_implemented_error raises a correctly formatted error."""
        with self.assertRaisesRegex(
            NotImplementedError,
            "fake_method has not been implemented for Mock.",
        ):
            self.pwm._not_implemented_error("fake_method")

    def test_setup(self) -> None:
        """Verifies setup calls DHI prepare."""
        pwm = self.MockPWM()
        pwm.setup()
        pwm._dhi.prepare.assert_called_once()

    def test_status(self) -> None:
        """Verifies status defaults to ACTIVE after initialization."""
        pwm = self.MockPWM()
        self.assertEqual(pwm.status(), power_management.PWMStatus.ACTIVE)

    @mock.patch("time.sleep")
    def test_suspend_resume_ram(self, mock_sleep) -> None:
        """Verifies suspend_resume_ram calls abstract methods and sleep."""
        pwm = self.MockPWM()

        pwm.suspend_resume_ram(suspension_time=5)

        self.assertTrue(pwm.suspend_to_ram_called)
        mock_sleep.assert_called_once_with(5)
        self.assertTrue(pwm.resume_from_ram_called)

    @mock.patch("time.sleep")
    def test_suspend_resume_disk(self, mock_sleep) -> None:
        """Verifies suspend_resume_disk calls abstract methods and sleep."""
        pwm = self.MockPWM()

        pwm.suspend_resume_disk(suspension_time=10)

        self.assertTrue(pwm.suspend_to_disk_called)
        mock_sleep.assert_called_once_with(10)
        self.assertTrue(pwm.resume_from_disk_called)

    @mock.patch("time.sleep")
    def test_power_off_on(self, mock_sleep) -> None:
        """Verifies power_off_on calls abstract methods and sleep."""
        pwm = self.MockPWM()

        pwm.power_off_on(suspension_time=2)

        self.assertTrue(pwm.power_off_called)
        mock_sleep.assert_called_once_with(2)
        self.assertTrue(pwm.power_on_called)


class PowerManagementTest(unittest.TestCase):

    def test_cannot_instantiate_abstract_base_class(self) -> None:
        """Verifies that PowerManagement cannot be instantiated directly."""
        with self.assertRaises(TypeError):
            power_management.PowerManagement(
                dhi_mockers.MockDhi(),
                device_mockers.MockSdvAdb(),
                device_mockers.MockSdvInfo(),
            )

    def test_status_enum_values(self) -> None:
        """Verifies the PWMStatus enum contains expected values."""
        self.assertTrue(hasattr(power_management.PWMStatus, "ACTIVE"))
        self.assertTrue(
            hasattr(power_management.PWMStatus, "PREPARED_FOR_RAM_SUSPEND")
        )
        self.assertTrue(
            hasattr(power_management.PWMStatus, "PREPARED_FOR_DISK_SUSPEND")
        )
        self.assertTrue(
            hasattr(power_management.PWMStatus, "PREPARED_FOR_POWER_OFF")
        )
        self.assertTrue(
            hasattr(power_management.PWMStatus, "SUSPENDED_TO_DISK")
        )
        self.assertTrue(hasattr(power_management.PWMStatus, "SUSPENDED_TO_RAM"))
        self.assertTrue(hasattr(power_management.PWMStatus, "POWERED_OFF"))

    def test_power_management_error_inherits_controller_error(self) -> None:
        """Verifies that PowerManagementError is a ControllerError."""
        self.assertTrue(
            issubclass(
                power_management.PowerManagementError, signals.ControllerError
            )
        )


if __name__ == "__main__":
    unittest.main()
