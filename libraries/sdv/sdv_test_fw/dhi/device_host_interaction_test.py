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

from mobly.controllers.android_device_lib import adb
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.dhi import hardware_dhi
from sdv_test_fw.dhi import local_cuttlefish_dhi
from sdv_test_fw.dhi import remote_cuttlefish_dhi
from sdv_test_fw.host import cvd
from sdv_test_fw.host import host_orchestrator
from sdv_test_fw.host import qvm_manager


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
            device_host_interaction.VMStatus.from_str('Suspended'),
            device_host_interaction.VMStatus.SUSPENDED,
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
            mock_device_info = mock.MagicMock()
            mock_device_info.instance_name = 'instance1'

            super().__init__(
                mock.MagicMock(), mock_device_info, mock.MagicMock()
            )

            self.fake_status = device_host_interaction.VMStatus.UNKNOWN

        @property
        def implementation_info(self):
            return 'mock'

        def status(self) -> device_host_interaction.VMStatus:
            return self.fake_status

        # Provide empty implementations for required abstract methods
        def prepare(self):
            pass

        def stop(self):
            pass

        def start(self):
            pass

        def restart(self):
            pass

        def powerbtn(self):
            pass

        def checkpoint_no_silent_restart(self):
            pass

        def verify_no_silent_restart(self):
            pass

    def setUp(self):
        self.dhi = self.MockDHI()

    def test_is_running(self):
        self.dhi.fake_status = device_host_interaction.VMStatus.RUNNING
        self.assertTrue(self.dhi.is_running())
        self.assertFalse(self.dhi.is_suspended())

    def test_is_suspended(self):
        self.dhi.fake_status = device_host_interaction.VMStatus.SUSPENDED
        self.assertTrue(self.dhi.is_suspended())
        self.assertFalse(self.dhi.is_running())

    def test_boolean_properties_false_on_other_status(self):
        self.dhi.fake_status = device_host_interaction.VMStatus.UNKNOWN
        self.assertFalse(self.dhi.is_running())
        self.assertFalse(self.dhi.is_suspended())

    def test_device_goes_offline_success(self):
        self.dhi._device_goes_offline()
        self.dhi._adb_device.wait_for_device_offline.assert_called_once()

    def test_device_goes_offline_raises_error(self):
        self.dhi._adb_device.wait_for_device_offline.side_effect = Exception(
            'test error'
        )
        with self.assertRaises(
            device_host_interaction.DeviceHostInteractionError
        ):
            self.dhi._device_goes_offline()

    def test_device_goes_online_and_responds_success(self):
        self.dhi._adb_device.is_shell_reachable.return_value = True
        self.dhi._device_goes_online_and_responds()
        self.dhi._adb_device.wait_for_device_online.assert_called_once()
        self.dhi._adb_device.is_shell_reachable.assert_called_once()

    def test_device_goes_online_and_responds_raises_error_on_timeout(self):
        self.dhi._adb_device.wait_for_device_online.side_effect = (
            adb.AdbTimeoutError('cmd', 10)
        )
        with self.assertRaises(
            device_host_interaction.DeviceHostInteractionError
        ):
            self.dhi._device_goes_online_and_responds()

    def test_device_goes_online_and_responds_raises_error_on_unreachable(self):
        self.dhi._adb_device.is_shell_reachable.return_value = False
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'Device is not reachable by ADB',
        ):
            self.dhi._device_goes_online_and_responds()


class DhiTestCase(unittest.TestCase):
    """Base class for DHI tests with common utilities."""

    def setUp(self):
        super().setUp()
        self.mock_adb_device = mock.MagicMock()
        self.mock_device_info = mock.MagicMock()
        self.mock_device_info.instance_number = 1
        self.mock_host_manager = mock.MagicMock()

    def get_time_advancer(self, step):
        """Returns a stateful function to simulate advancing time."""

        def advancer():
            advancer.current_time += step
            return advancer.current_time

        # Initialize the state. Time implicitly starts at 0.
        advancer.current_time = 0.0 - step
        return advancer

    def assert_not_implemented_methods(self, methods):
        for method_name in methods:
            with self.subTest(method=method_name):
                with self.assertRaises(NotImplementedError):
                    getattr(self.dhi, method_name)()

    def assert_methods_called_with(self, methods, expected_arg):
        with mock.patch.object(
            self.dhi, '_device_goes_offline'
        ), mock.patch.object(
            self.dhi, '_device_goes_online_and_responds'
        ), mock.patch(
            'sdv_test_fw.verification.polling.wait_for_true_or_raise_exception'
        ):
            for method_info in methods:
                method_name = method_info['name']
                mock_host_method = method_info['host_method']
                expected_kwargs = method_info.get('kwargs', {})
                with self.subTest(method=method_name):
                    getattr(self.dhi, method_name)()
                    mock_host_method.assert_called_once_with(
                        expected_arg, **expected_kwargs
                    )

    def assert_methods_raise_dhi_error(self, methods, error):
        for method_info in methods:
            method_name = method_info['name']
            host_method = method_info['host_method']
            with self.subTest(method=method_name):
                host_method.side_effect = error
                with self.assertRaises(
                    device_host_interaction.DeviceHostInteractionError
                ):
                    getattr(self.dhi, method_name)()


class HardwareTest(DhiTestCase):

    def setUp(self):
        super().setUp()

        self.mock_device_info.qvm_guest_name = 'sdv-1'
        self.dhi = hardware_dhi.HardwareDHI(
            self.mock_adb_device, self.mock_device_info, self.mock_host_manager
        )
        self.mock_host_manager.get_vm_status.return_value = (
            qvm_manager.QvmStatus.RUNNING
        )
        self.implemented_methods = [
            {
                'name': 'status',
                'host_method': self.mock_host_manager.get_vm_status,
            },
            {
                'name': 'powerbtn',
                'host_method': self.mock_host_manager.powerbtn,
            },
        ]

    def assert_methods_called_with(self, methods, expected_arg):
        with mock.patch.object(self.dhi, '_device_wakes_up'):
            super().assert_methods_called_with(methods, expected_arg)

    def test_not_implemented_methods_raise_error(self):
        # Verify that calling methods that are not implemented raises an error.
        self.assert_not_implemented_methods(['stop', 'start', 'restart'])

    def test_implementation(self):
        # Verify the implementation is instantiated correctly by retrieving its info.
        self.assertEqual(self.dhi.implementation_info, 'hardware')

    def test_prepare(self):
        self.mock_host_manager.get_device_enable_powerbtn_cmd.return_value = (
            'mock_cmd'
        )

        self.dhi.prepare()

        self.mock_host_manager.prepare_vm.assert_called_once_with('sdv-1')
        self.mock_host_manager.get_device_enable_powerbtn_cmd.assert_called_once_with(
            'sdv-1'
        )
        self.mock_adb_device.execute_shell_command.assert_called_once_with(
            'mock_cmd'
        )
        self.assertTrue(self.dhi._prepared)

    def test_methods_success(self):
        # Bypass preparation flag
        self.dhi._prepared = True
        self.assert_methods_called_with(self.implemented_methods, 'sdv-1')

    def test_status_returns_running(self):
        self.mock_host_manager.get_vm_status.return_value = (
            qvm_manager.QvmStatus.RUNNING
        )
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.RUNNING
        )

    def test_status_returns_suspended(self):
        self.mock_host_manager.get_vm_status.return_value = (
            qvm_manager.QvmStatus.SUSPENDED
        )
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.SUSPENDED
        )

    def test_status_returns_stopped_when_not_available(self):
        self.mock_host_manager.get_vm_status.return_value = (
            qvm_manager.QvmStatus.NOT_AVAILABLE
        )
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.STOPPED
        )

    def test_status_returns_unknown(self):
        self.mock_host_manager.get_vm_status.return_value = (
            qvm_manager.QvmStatus.UNKNOWN
        )
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.UNKNOWN
        )

    def test_powerbtn_raises_error_when_not_prepared(self):
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'powerbtn requires VM preparation',
        ):
            self.dhi.powerbtn()
        self.assertFalse(self.dhi._prepared)

    def test_methods_raise_dhi_error_on_qvm_error(self):
        # Bypass preparation flag
        self.dhi._prepared = True
        self.assert_methods_raise_dhi_error(
            self.implemented_methods, qvm_manager.QvmManagerError('test error')
        )

    def test_checkpoint_no_silent_restart_success(self):
        self.dhi.checkpoint_no_silent_restart()
        self.mock_host_manager.update_vm_pid.assert_called_once_with('sdv-1')

    def test_checkpoint_no_silent_restart_raises_error_on_qvm_error(self):
        self.mock_host_manager.update_vm_pid.side_effect = (
            qvm_manager.QvmManagerError('test error')
        )
        with self.assertRaises(
            device_host_interaction.DeviceHostInteractionError
        ):
            self.dhi.checkpoint_no_silent_restart()

    def test_verify_no_silent_restart_success(self):
        self.mock_host_manager.get_current_vm_pid.return_value = '1234'
        self.mock_host_manager.get_stored_vm_pid.return_value = '1234'
        self.dhi.verify_no_silent_restart()
        self.mock_host_manager.get_current_vm_pid.assert_called_once_with(
            'sdv-1'
        )
        self.mock_host_manager.get_stored_vm_pid.assert_called_once_with(
            'sdv-1'
        )

    def test_verify_no_silent_restart_failure(self):
        self.mock_host_manager.get_current_vm_pid.return_value = '5678'
        self.mock_host_manager.get_stored_vm_pid.return_value = '1234'
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'VM sdv-1 restarted silently.',
        ):
            self.dhi.verify_no_silent_restart()

    def test_verify_no_silent_restart_raises_error_on_qvm_error(self):
        self.mock_host_manager.get_current_vm_pid.side_effect = (
            qvm_manager.QvmManagerError('test error')
        )
        with self.assertRaises(
            device_host_interaction.DeviceHostInteractionError
        ):
            self.dhi.verify_no_silent_restart()

    def test_device_wakes_up_success(self):
        with mock.patch.object(self.dhi, 'is_running', return_value=True):
            self.dhi._device_wakes_up()

    @mock.patch('sdv_test_fw.verification.polling.time.time')
    @mock.patch('sdv_test_fw.verification.polling.time.sleep')
    def test_device_wakes_up_raises_error_on_timeout(
        self, mock_sleep, mock_time
    ):
        # Explicitly setting the start time and the increment step
        mock_time.side_effect = self.get_time_advancer(step=31)

        with mock.patch.object(self.dhi, 'is_running', return_value=False):
            with self.assertRaisesRegex(
                device_host_interaction.DeviceHostInteractionError,
                'Device did not wake up after powerbtn',
            ):
                self.dhi._device_wakes_up()


class LocalCuttlefishTest(DhiTestCase):

    def setUp(self):
        super().setUp()

        self.mock_cvd_proxy = self.mock_host_manager

        self.dhi = local_cuttlefish_dhi.LocalCuttlefishDHI(
            self.mock_adb_device, self.mock_device_info, self.mock_cvd_proxy
        )

        self.mock_device_info.default_local_config_name = 'sdv_core_instance1'
        # Default to an empty JSON array so json.loads() does not throw a TypeError
        self.mock_cvd_proxy.status.return_value = '[]'
        self.implemented_methods = [
            {'name': 'stop', 'host_method': self.mock_cvd_proxy.stop},
            {
                'name': 'start',
                'host_method': self.mock_cvd_proxy.start,
                'kwargs': {'extra_args': ['--config=sdv_core_instance1']},
            },
            {'name': 'restart', 'host_method': self.mock_cvd_proxy.restart},
            {
                'name': 'powerbtn',
                'host_method': self.mock_cvd_proxy.powerbutton,
            },
            {'name': 'status', 'host_method': self.mock_cvd_proxy.status},
        ]

    def test_implementation(self):
        # Verify the implementation is instantiated correctly by retrieving its info.
        self.assertEqual(self.dhi.implementation_info, 'local CF VM')

    def test_prepare(self):
        self.dhi.prepare()
        self.assertTrue(self.dhi._prepared)

    def test_instance_id_retrieval(self):
        # setUp uses instance_number = 1, so _instance_id should be '1'.
        self.assertEqual(self.dhi._instance_id, '1')

    def test_methods_success(self):
        self.assert_methods_called_with(self.implemented_methods, '1')

    def test_status_return_value(self):
        self.mock_cvd_proxy.status.return_value = '[{"status": "Running"}]'
        self.mock_adb_device.is_shell_reachable.return_value = True
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.RUNNING
        )

    def test_status_returns_suspended_when_running_but_unreachable(self):
        self.mock_cvd_proxy.status.return_value = '[{"status": "Running"}]'
        self.mock_adb_device.is_shell_reachable.return_value = False
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.SUSPENDED
        )

    def test_status_return_value_empty(self):
        self.mock_cvd_proxy.status.return_value = '[]'
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.UNKNOWN
        )

    def test_status_return_no_status(self):
        self.mock_cvd_proxy.status.return_value = '[{"no_status": "value"}]'
        self.assertEqual(
            self.dhi.status(), device_host_interaction.VMStatus.UNKNOWN
        )

    def test_methods_raise_dhi_error_on_cvd_error(self):
        self.assert_methods_raise_dhi_error(
            self.implemented_methods, cvd.CvdError('test error')
        )

    def test_checkpoint_no_silent_restart_logs_warning(self):
        with mock.patch.object(self.dhi.log, 'warning') as mock_warning:
            self.dhi.checkpoint_no_silent_restart()
            mock_warning.assert_called_once_with(
                'No-silent-restart verification is not supported in Cuttlefish.'
            )

    def test_verify_no_silent_restart_logs_warning(self):
        with mock.patch.object(self.dhi.log, 'warning') as mock_warning:
            self.dhi.verify_no_silent_restart()
            mock_warning.assert_called_once_with(
                'No-silent-restart verification is not supported in Cuttlefish.'
            )


class RemoteCuttlefishTest(DhiTestCase):

    def setUp(self):
        super().setUp()

        self.mock_ho = self.mock_host_manager

        self.dhi = remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            self.mock_adb_device,
            self.mock_device_info,
            self.mock_ho,
            is_multivm_request=False,
        )

        self.implemented_methods = [
            {'name': 'stop', 'host_method': self.mock_ho.stop},
            {'name': 'start', 'host_method': self.mock_ho.start},
            {'name': 'restart', 'host_method': self.mock_ho.restart},
            {'name': 'powerbtn', 'host_method': self.mock_ho.powerbtn},
        ]

    def test_not_implemented_methods_raise_error(self):
        # Verify that calling methods that are not implemented raises an error.
        self.assert_not_implemented_methods(['status'])

    def test_implementation(self):
        # Verify the implementation is instantiated correctly by retrieving its info.
        self.assertEqual(self.dhi.implementation_info, 'remote CF VM')

    def test_prepare(self):
        self.dhi.prepare()
        self.assertTrue(self.dhi._prepared)

    def test_device_id_calculation(self):
        # setUp uses instance_number = 1, so device_id should be 0.
        self.assertEqual(self.dhi._device_id, 0)

    def test_methods_success(self):
        self.assert_methods_called_with(self.implemented_methods, 0)

    def test_methods_raise_dhi_error_on_ho_error(self):
        self.assert_methods_raise_dhi_error(
            self.implemented_methods,
            host_orchestrator.HostOrchestratorError('test error'),
        )

    def test_checkpoint_no_silent_restart_logs_warning(self):
        with mock.patch.object(self.dhi.log, 'warning') as mock_warning:
            self.dhi.checkpoint_no_silent_restart()
            mock_warning.assert_called_once_with(
                'No-silent-restart verification is not supported in Cuttlefish.'
            )

    def test_verify_no_silent_restart_logs_warning(self):
        with mock.patch.object(self.dhi.log, 'warning') as mock_warning:
            self.dhi.verify_no_silent_restart()
            mock_warning.assert_called_once_with(
                'No-silent-restart verification is not supported in Cuttlefish.'
            )

    def test_restart_raises_error_on_multivm_request(self):
        multivm_dhi = remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            self.mock_adb_device,
            self.mock_device_info,
            self.mock_ho,
            is_multivm_request=True,
        )
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'Restarting a VM is not supported in multiVM scenarios.',
        ):
            multivm_dhi.restart()

    def test_start_raises_error_on_multivm_request(self):
        multivm_dhi = remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            self.mock_adb_device,
            self.mock_device_info,
            self.mock_ho,
            is_multivm_request=True,
        )
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'Starting a VM is not supported in multiVM scenarios.',
        ):
            multivm_dhi.start()

    def test_stop_raises_error_on_multivm_request(self):
        multivm_dhi = remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            self.mock_adb_device,
            self.mock_device_info,
            self.mock_ho,
            is_multivm_request=True,
        )
        with self.assertRaisesRegex(
            device_host_interaction.DeviceHostInteractionError,
            'Stopping a VM is not supported in multiVM scenarios.',
        ):
            multivm_dhi.stop()


if __name__ == '__main__':
    unittest.main()
