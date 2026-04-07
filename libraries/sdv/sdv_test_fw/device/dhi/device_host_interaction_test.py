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

from sdv_test_fw.device.dhi import device_host_interaction
from sdv_test_fw.device.dhi import hardware_dhi
from sdv_test_fw.device.dhi import local_cuttlefish_dhi
from sdv_test_fw.device.dhi import remote_cuttlefish_dhi


class VMStatusTest(unittest.TestCase):

    def test_from_str_valid_states(self):
        self.assertEqual(
            device_host_interaction.VMStatus.from_str('running'),
            device_host_interaction.VMStatus.RUNNING,
        )
        self.assertEqual(
            device_host_interaction.VMStatus.from_str('STOPPED'),
            device_host_interaction.VMStatus.STOPPED,
        )
        self.assertEqual(
            device_host_interaction.VMStatus.from_str('Starting'),
            device_host_interaction.VMStatus.STARTING,
        )

    def test_from_str_invalid_state_returns_unknown(self):
        self.assertEqual(
            device_host_interaction.VMStatus.from_str('invalid_state_123'),
            device_host_interaction.VMStatus.UNKNOWN,
        )

    def test_from_none_state_returns_unknown(self):
        self.assertEqual(
            device_host_interaction.VMStatus.from_str(None),
            device_host_interaction.VMStatus.UNKNOWN,
        )


class DhiBaseLogicTest(unittest.TestCase):
    """Tests the shared boolean logic in the DeviceHostInteraction base class."""

    class MockDHI(device_host_interaction.DeviceHostInteraction):
        """Minimal concrete class to allow testing of base methods."""

        def __init__(self):
            self.fake_status = device_host_interaction.VMStatus.UNKNOWN

        @property
        def implementation_info(self):
            return 'mock'

        def status(self) -> device_host_interaction.VMStatus:
            return self.fake_status

        # Provide empty implementations for required abstract methods
        def cleanup_tasks(self):
            pass

        def stop(self):
            pass

        def start(self):
            pass

        def restart(self):
            pass

        def powerwash(self):
            pass

        def powerbtn(self):
            pass

    def setUp(self):
        self.dhi = self.MockDHI()

    def test_running_status(self):
        self.dhi.fake_status = device_host_interaction.VMStatus.RUNNING
        self.assertTrue(self.dhi._is_running())
        self.assertFalse(self.dhi._is_stopped())

    def test_stopped_status(self):
        self.dhi.fake_status = device_host_interaction.VMStatus.STOPPED
        self.assertTrue(self.dhi._is_stopped())
        self.assertFalse(self.dhi._is_running())

    def test_unknown_status(self):
        self.dhi.fake_status = device_host_interaction.VMStatus.UNKNOWN
        self.assertFalse(self.dhi._is_running())
        self.assertFalse(self.dhi._is_stopped())


class DhiTestCase(unittest.TestCase):
    """Base class for DHI tests with common utilities."""

    def assert_not_implemented_methods(self, methods):
        for method_name in methods:
            with self.subTest(method=method_name):
                with self.assertRaises(NotImplementedError):
                    getattr(self.dhi, method_name)()


class HardwareTest(DhiTestCase):

    def setUp(self):
        super().setUp()

        mock_adb_device = mock.MagicMock()
        mock_device_info = mock.MagicMock()
        self.dhi = hardware_dhi.HardwareDHI(mock_adb_device, mock_device_info)

    def test_not_implemented_methods_raise_error(self):
        # Verify that calling methods that are not implemented raises an error.
        self.assert_not_implemented_methods(
            ['status', 'stop', 'start', 'restart', 'powerwash', 'powerbtn']
        )

    def test_implementation(self):
        # Verify the implementation is instantiated correctly by retrieving its info.
        self.assertEqual(self.dhi.implementation_info, 'hardware')


class LocalCuttlefishTest(DhiTestCase):

    def setUp(self):
        super().setUp()

        mock_adb_device = mock.MagicMock()
        mock_device_info = mock.MagicMock()
        self.dhi = local_cuttlefish_dhi.LocalCuttlefishDHI(
            mock_adb_device, mock_device_info
        )

    def test_not_implemented_methods_raise_error(self):
        # Verify that calling methods that are not implemented raises an error.
        self.assert_not_implemented_methods(
            ['status', 'stop', 'start', 'restart', 'powerwash', 'powerbtn']
        )

    def test_implementation(self):
        # Verify the implementation is instantiated correctly by retrieving its info.
        self.assertEqual(self.dhi.implementation_info, 'local CF VM')


class RemoteCuttlefishTest(DhiTestCase):

    def setUp(self):
        super().setUp()

        mock_adb_device = mock.MagicMock()
        mock_device_info = mock.MagicMock()
        mock_device_info.instance_number = 1
        user_params = {'ho_base_url': 'http://localhost'}

        # Patch host_orchestrator since it is required by RemoteCuttlefishDHI
        patcher = mock.patch(
            'sdv_test_fw.device.dhi.remote_cuttlefish_dhi.host_orchestrator',
            create=True,
        )
        patcher.start()
        self.addCleanup(patcher.stop)

        self.dhi = remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            mock_adb_device, mock_device_info, user_params
        )

    def test_not_implemented_methods_raise_error(self):
        # Verify that calling methods that are not implemented raises an error.
        self.assert_not_implemented_methods(
            ['status', 'stop', 'start', 'restart', 'powerwash', 'powerbtn']
        )

    def test_implementation(self):
        # Verify the implementation is instantiated correctly by retrieving its info.
        self.assertEqual(self.dhi.implementation_info, 'remote CF VM')

    def test_device_id_calculation(self):
        # setUp uses instance_number = 1, so device_id should be 0.
        self.assertEqual(self.dhi._device_id, 0)


class RemoteCuttlefishInitTest(unittest.TestCase):

    def test_init_fails_without_ho_url(self):
        mock_adb_device = mock.MagicMock()
        mock_device_info = mock.MagicMock()
        user_params = {}  # No ho_base_url

        with self.assertRaises(
            device_host_interaction.DeviceHostInteractionError
        ):
            remote_cuttlefish_dhi.RemoteCuttlefishDHI(
                mock_adb_device, mock_device_info, user_params
            )


if __name__ == '__main__':
    unittest.main()
