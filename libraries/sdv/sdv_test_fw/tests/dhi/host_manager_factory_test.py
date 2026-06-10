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

from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.dhi import host_manager_factory


class HostManagerFactoryTest(unittest.TestCase):

    def setUp(self):
        self.mock_device_info = mock.MagicMock()
        self.mock_device_info.ip = '192.168.1.1'
        self.user_params = {}
        # Reset the singleton for isolation
        host_manager_factory._host_manager = None

    @mock.patch('sdv_test_fw.dhi.host_manager_factory.qvm_manager.QvmManager')
    def test_get_host_manager_hardware_returns_qvm(self, mock_qvm_class):
        self.mock_device_info.is_hardware = True
        self.mock_device_info.is_cuttlefish = False

        manager = host_manager_factory.get_host_manager(
            self.mock_device_info, self.user_params
        )

        mock_qvm_class.assert_called_once_with(
            hypervisor_ip=self.mock_device_info.ip, is_local_run=mock.ANY
        )
        mock_qvm_class.return_value.connect.assert_called_once()
        self.assertEqual(manager, mock_qvm_class.return_value)

    @mock.patch('sdv_test_fw.dhi.host_manager_factory.cvd.CvdProxy')
    @mock.patch('sdv_test_fw.dhi.host_manager_factory.context.is_local_run')
    def test_get_host_manager_local_cf_returns_cvd(
        self, mock_is_local, mock_cvd_class
    ):
        self.mock_device_info.is_cuttlefish = True
        self.mock_device_info.is_hardware = False
        mock_is_local.return_value = True

        manager = host_manager_factory.get_host_manager(
            self.mock_device_info, self.user_params
        )

        mock_cvd_class.assert_called_once()
        self.assertEqual(manager, mock_cvd_class.return_value)

    @mock.patch(
        'sdv_test_fw.dhi.host_manager_factory.host_orchestrator.HostOrchestrator'
    )
    @mock.patch('sdv_test_fw.dhi.host_manager_factory.context.is_local_run')
    def test_get_host_manager_remote_cf_returns_ho(
        self, mock_is_local, mock_ho_class
    ):
        self.mock_device_info.is_cuttlefish = True
        self.mock_device_info.is_hardware = False
        mock_is_local.return_value = False
        self.user_params['ho_base_url'] = 'http://ho.api'

        manager = host_manager_factory.get_host_manager(
            self.mock_device_info, self.user_params
        )

        mock_ho_class.assert_called_once_with('http://ho.api')
        self.assertEqual(manager, mock_ho_class.return_value)

    @mock.patch('sdv_test_fw.dhi.host_manager_factory.context.is_local_run')
    def test_get_host_manager_remote_cf_no_url_raises_error(
        self, mock_is_local
    ):
        self.mock_device_info.is_cuttlefish = True
        self.mock_device_info.is_hardware = False
        mock_is_local.return_value = False

        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError, 'ho_base_url'
        ):
            host_manager_factory.get_host_manager(
                self.mock_device_info, self.user_params
            )

    def test_get_host_manager_singleton_behavior(self):
        self.mock_device_info.is_hardware = True
        self.mock_device_info.is_cuttlefish = False
        with mock.patch(
            'sdv_test_fw.dhi.host_manager_factory.qvm_manager.QvmManager'
        ) as mock_qvm:
            manager1 = host_manager_factory.get_host_manager(
                self.mock_device_info, self.user_params
            )
            manager2 = host_manager_factory.get_host_manager(
                self.mock_device_info, self.user_params
            )

            self.assertEqual(mock_qvm.call_count, 1)
            self.assertIs(manager1, manager2)

    def test_get_host_manager_missing_args_raises_error(self):
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'must be provided on the first call',
        ):
            host_manager_factory.get_host_manager()

    def test_get_host_manager_without_args_returns_singleton(self):
        mock_manager = mock.MagicMock()
        host_manager_factory._host_manager = mock_manager

        self.assertIs(host_manager_factory.get_host_manager(), mock_manager)

    def test_cleanup_host_manager(self):
        mock_manager = mock.MagicMock()
        host_manager_factory._host_manager = mock_manager

        host_manager_factory.cleanup_host_manager()

        mock_manager.disconnect.assert_called_once()
        self.assertIsNone(host_manager_factory._host_manager)


if __name__ == '__main__':
    unittest.main()
