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
