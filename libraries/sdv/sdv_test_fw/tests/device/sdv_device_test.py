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
from sdv_test_fw.device import sdv_device


class BaseSdvDeviceTest(unittest.TestCase):
    """Base class providing a standard SdvDevice test fixture."""

    def setUp(self):
        self.android_device_mock = device_mockers.MockAndroidDevice()
        self.user_params = {"param1": "value1"}

        # SdvInfo requires a valid build flavor to parse during initialization,
        # which is automatically provided by MockAndroidDevice.
        self.sdv_device = sdv_device.SdvDevice(
            self.android_device_mock, self.user_params
        )


class SdvDeviceInitializationTest(BaseSdvDeviceTest):
    """Tests for SdvDevice initialization using black-box behavior."""

    def test_initialization(self):
        """Tests that SdvDevice wires up its internal wrappers correctly."""
        # Black box verification: it should proxy services perfectly
        self.assertEqual(
            self.sdv_device.services(), self.android_device_mock.services
        )

        # Ensure the adb wrapper got created securely
        self.assertIsNotNone(self.sdv_device.adb())


class SdvDevicePropertyTest(BaseSdvDeviceTest):
    """Tests for SdvDevice properties and accessors."""

    @mock.patch(
        "sdv_test_fw.device.sdv_device.dhi_factory.create_dhi_controller"
    )
    def test_vm_lazy_loading(self, mock_create_dhi_controller):
        """Tests that the vm property initializes the DHI controller lazily."""
        # First access
        vm1 = self.sdv_device.vm

        mock_create_dhi_controller.assert_called_once_with(
            self.sdv_device.adb(),
            self.sdv_device.info,
            self.user_params,
        )
        self.assertEqual(vm1, mock_create_dhi_controller.return_value)

        # Second access
        vm2 = self.sdv_device.vm

        # Ensure it was not called again
        mock_create_dhi_controller.assert_called_once()
        self.assertEqual(vm1, vm2)

    @mock.patch(
        "sdv_test_fw.device.sdv_device.power_management_factory.create_power_management_controller"
    )
    @mock.patch(
        "sdv_test_fw.device.sdv_device.dhi_factory.create_dhi_controller"
    )
    def test_pwm_lazy_loading(
        self, mock_create_dhi_controller, mock_create_pwm_controller
    ):
        """Tests that the pwm property initializes the PWM controller lazily."""
        # First access
        pwm1 = self.sdv_device.pwm

        mock_create_pwm_controller.assert_called_once_with(
            self.sdv_device.vm,
            self.sdv_device.adb(),
            self.sdv_device.info,
        )
        self.assertEqual(pwm1, mock_create_pwm_controller.return_value)

        # Second access
        pwm2 = self.sdv_device.pwm

        # Ensure it was not called again
        mock_create_pwm_controller.assert_called_once()
        self.assertEqual(pwm1, pwm2)

    def test_services_accessor(self):
        """Tests the services() accessor."""
        self.assertEqual(
            self.sdv_device.services(), self.android_device_mock.services
        )

    def test_recover_device_safely_skips_uninitialized_controllers(self):
        """Verifies recover_device does not instantiate lazy properties."""
        self.sdv_device.recover_device()
        self.assertIsNone(self.sdv_device._vm_instance)
        self.assertIsNone(self.sdv_device._pwm_instance)

    @mock.patch(
        "sdv_test_fw.device.sdv_device.dhi_factory.create_dhi_controller"
    )
    def test_recover_device_calls_vm_recovery_when_instantiated(
        self, mock_create_dhi_controller
    ):
        """Verifies recover_device invokes recovery on the VM controller if initialized."""
        # Triggers lazy initialization of vm only
        _ = self.sdv_device.vm

        self.sdv_device.recover_device()

        mock_create_dhi_controller.return_value.recover_device.assert_called_once()
        self.assertIsNone(self.sdv_device._pwm_instance)

    @mock.patch(
        "sdv_test_fw.device.sdv_device.power_management_factory.create_power_management_controller"
    )
    @mock.patch(
        "sdv_test_fw.device.sdv_device.dhi_factory.create_dhi_controller"
    )
    def test_recover_device_calls_pwm_recovery_when_instantiated(
        self, mock_create_dhi_controller, mock_create_pwm_controller
    ):
        """Verifies recover_device invokes recovery on the PWM controller if initialized."""
        # Triggers lazy initialization of pwm.
        # Note: initializing pwm internally accesses vm, so both are created.
        _ = self.sdv_device.pwm

        self.sdv_device.recover_device()

        mock_create_pwm_controller.return_value.recover_device.assert_called_once()


if __name__ == "__main__":
    unittest.main()
