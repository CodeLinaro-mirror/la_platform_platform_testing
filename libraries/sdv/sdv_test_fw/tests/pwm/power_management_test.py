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

        @property
        def implementation_info(self) -> str:
            return "Mock"

        def _commit_suspend_to_ram(self) -> None:
            pass

        def prepare_to_suspend_to_ram(self) -> None:
            pass

        def prepare_to_suspend_to_disk(self) -> None:
            pass

        def prepare_to_power_off(self) -> None:
            pass

        def cancel(self) -> None:
            pass

        def _finalize_resume_from_ram(self) -> None:
            pass

        def _commit_suspend_to_disk(self) -> None:
            pass

        def _finalize_resume_from_disk(self) -> None:
            pass

        def _commit_power_off(self) -> None:
            pass

        def _finalize_power_on(self) -> None:
            pass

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
        self.pwm.setup()
        self.pwm._dhi.prepare.assert_called_once()

    def test_status(self) -> None:
        """Verifies status defaults to ACTIVE after initialization."""
        self.assertEqual(self.pwm.status(), power_management.PWMStatus.ACTIVE)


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
