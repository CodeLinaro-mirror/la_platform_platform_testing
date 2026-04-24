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
from sdv_test_fw.device.dhi import dhi_factory


class DhiFactoryTest(unittest.TestCase):

    def setUp(self):
        self.mock_adb_device = mock.MagicMock()
        self.mock_device_info = mock.MagicMock()
        self.user_params = {}
        self.mock_host_manager = mock.MagicMock()

        self.patcher_get_manager = mock.patch(
            'sdv_test_fw.device.dhi.host_manager_factory.get_host_manager'
        )
        self.mock_get_host_mgr = self.patcher_get_manager.start()
        self.mock_get_host_mgr.return_value = self.mock_host_manager
        self.addCleanup(self.patcher_get_manager.stop)

    @mock.patch('sdv_test_fw.device.dhi.hardware_dhi.HardwareDHI')
    def test_create_hardware_dhi_controller(self, mock_hw_dhi_class):
        self.mock_device_info.is_hardware = True

        result = dhi_factory.create_dhi_controller(
            self.mock_adb_device, self.mock_device_info, self.user_params
        )

        self.mock_get_host_mgr.assert_called_once_with(
            self.mock_device_info, self.user_params
        )
        mock_hw_dhi_class.assert_called_once_with(
            self.mock_adb_device, self.mock_device_info, self.mock_host_manager
        )
        self.assertEqual(result, mock_hw_dhi_class.return_value)

    @mock.patch(
        'sdv_test_fw.device.dhi.local_cuttlefish_dhi.LocalCuttlefishDHI'
    )
    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_local_run')
    def test_create_local_cuttlefish_dhi_controller(
        self, mock_is_local, mock_local_cf_class
    ):
        self.mock_device_info.is_hardware = False
        self.mock_device_info.is_cuttlefish = True
        mock_is_local.return_value = True

        result = dhi_factory.create_dhi_controller(
            self.mock_adb_device, self.mock_device_info, self.user_params
        )

        mock_local_cf_class.assert_called_once_with(
            self.mock_adb_device, self.mock_device_info, self.mock_host_manager
        )
        self.assertEqual(result, mock_local_cf_class.return_value)

    @mock.patch(
        'sdv_test_fw.device.dhi.remote_cuttlefish_dhi.RemoteCuttlefishDHI'
    )
    @mock.patch('sdv_test_fw.device.dhi.dhi_factory.context.is_local_run')
    def test_create_remote_cuttlefish_dhi_controller(
        self, mock_is_local, mock_remote_cf_class
    ):
        self.mock_device_info.is_hardware = False
        self.mock_device_info.is_cuttlefish = True
        mock_is_local.return_value = False

        result = dhi_factory.create_dhi_controller(
            self.mock_adb_device, self.mock_device_info, self.user_params
        )

        mock_remote_cf_class.assert_called_once_with(
            self.mock_adb_device,
            self.mock_device_info,
            self.mock_host_manager,
            mock.ANY,  # is_multivm_request does not matter for this test.
        )
        self.assertEqual(result, mock_remote_cf_class.return_value)

    def test_create_dhi_controller_unknown_architecture_raises_error(self):
        self.mock_device_info.is_hardware = False
        self.mock_device_info.is_cuttlefish = False

        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'Unknown device architecture.',
        ):
            dhi_factory.create_dhi_controller(
                self.mock_adb_device, self.mock_device_info, self.user_params
            )


if __name__ == '__main__':
    unittest.main()
