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

from sdv_test_fw.device.dhi import dhi_factory


class DhiFactoryTest(unittest.TestCase):

    def setUp(self):
        self.mock_adb_device = mock.MagicMock()
        self.mock_device_info = mock.MagicMock()
        self.user_params = {}
        # Reset the singleton to None before every test to ensure isolation
        dhi_factory._host_manager = None

    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.cvd.CvdProxy')
    @mock.patch(
        'sdv_test_fw.device.dhi.dhi_factory.local_cuttlefish_dhi.LocalCuttlefishDHI'
    )
    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_local_run')
    def test_create_local_cuttlefish_dhi(
        self, mock_is_local_run, mock_local_dhi_class, mock_cvd_proxy
    ):
        self.mock_device_info.is_cuttlefish = True
        mock_is_local_run.return_value = True

        result = dhi_factory.create_dhi_controller(
            self.mock_adb_device, self.mock_device_info, self.user_params
        )

        # Verify the manager was created and injected
        mock_cvd_proxy.assert_called_once()
        mock_local_dhi_class.assert_called_once_with(
            self.mock_adb_device,
            self.mock_device_info,
            mock_cvd_proxy.return_value,
        )
        self.assertEqual(result, mock_local_dhi_class.return_value)

    @mock.patch(
        'sdv_test_fw.device.dhi.dhi_factory.host_orchestrator.HostOrchestrator'
    )
    @mock.patch(
        'sdv_test_fw.device.dhi.dhi_factory.remote_cuttlefish_dhi.RemoteCuttlefishDHI'
    )
    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_multivm_request')
    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_local_run')
    def test_create_remote_cuttlefish_dhi(
        self,
        mock_is_local_run,
        mock_is_multivm_request,
        mock_remote_dhi_class,
        mock_ho_class,
    ):
        self.mock_device_info.is_cuttlefish = True
        mock_is_local_run.return_value = False
        mock_is_multivm_request.return_value = True
        self.user_params['ho_base_url'] = 'http://ho.example.com'

        result = dhi_factory.create_dhi_controller(
            self.mock_adb_device, self.mock_device_info, self.user_params
        )

        # Verify HostOrchestrator was created with correct URL and injected
        mock_ho_class.assert_called_once_with('http://ho.example.com')
        mock_remote_dhi_class.assert_called_once_with(
            self.mock_adb_device,
            self.mock_device_info,
            mock_ho_class.return_value,
            mock_is_multivm_request.return_value,
        )
        self.assertEqual(result, mock_remote_dhi_class.return_value)

    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.hardware_dhi.HardwareDHI')
    def test_create_hardware_dhi(self, mock_hw_dhi_class):
        self.mock_device_info.is_cuttlefish = False

        result = dhi_factory.create_dhi_controller(
            self.mock_adb_device, self.mock_device_info, self.user_params
        )

        # For HW, host_manager should be None
        mock_hw_dhi_class.assert_called_once_with(
            self.mock_adb_device, self.mock_device_info, None
        )
        self.assertEqual(result, mock_hw_dhi_class.return_value)

    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.cvd.CvdProxy')
    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_local_run')
    def test_get_host_manager_singleton_behavior(
        self, mock_is_local_run, mock_cvd_proxy
    ):
        """Verifies that the manager is only instantiated once."""
        self.mock_device_info.is_cuttlefish = True
        mock_is_local_run.return_value = True

        # Call twice
        dhi_factory.get_host_manager(self.mock_device_info, self.user_params)
        dhi_factory.get_host_manager(self.mock_device_info, self.user_params)

        # Proxy should only be created once
        self.assertEqual(mock_cvd_proxy.call_count, 1)

    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_local_run')
    def test_remote_cuttlefish_raises_error_missing_url(
        self, mock_is_local_run
    ):
        from sdv_test_fw.device.dhi import device_host_interaction

        self.mock_device_info.is_cuttlefish = True
        mock_is_local_run.return_value = False
        self.user_params = {}  # Missing ho_base_url

        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'Remote CF execution requires ho_base_url',
        ):
            dhi_factory.create_dhi_controller(
                self.mock_adb_device, self.mock_device_info, self.user_params
            )


if __name__ == '__main__':
    unittest.main()
