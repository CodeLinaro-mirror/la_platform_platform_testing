# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.


"""SDV sample 'CUJ-Core-31' test.

Test is based on CORE-CUJ catalog and samples.


Verifies:
* SDV orchestration on VM start-up via textproto configurations.
* Correct initialization of ServiceBundleFoo and ServiceBundleBar.
* End-to-End TLS authentication is DISABLED when VMs are in unlocked mode.
"""

import logging
from absl.testing import parameterized
import cuj_utils
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.verification import polling


class SdvCujCore31Test(sdv_base_test.SdvBaseTestClass, parameterized.TestCase):

    SAMPLES_LOGCAT_ARGS_LIFECYCLE_MANAGER = '*:F lifecycle_manager:*'

    # Global VM properties
    SYS_PROP_LOG_TAG = 'persist.log.tag'
    LOG_LEVEL_VERBOSE = 'V'
    SYS_PROP_ORCH_PATH = 'persist.sdv.orchestrator_config_path'

    SYS_PROP_ORCH_PATH_FOO = 'etc/orch/vm_foo_orch_config.textproto'
    SYS_PROP_ORCH_PATH_BAR = 'etc/orch/vm_bar_orch_config.textproto'

    STARTING_BUNDLE_REGEX = (
        'Starting service'
        ' bundle.*sdvPackageName:.*{package_name}.*{bundle_name}'
    )
    TLS_DISABLED_TEXT = 'TLS is disabled'

    ERROR_MESSAGE_BUNDLE_NOT_STARTED = (
        '\n[FAILURE]: Service Bundle {bundle_name} expected to be started.'
    )
    ERROR_MESSAGE_TLS_NOT_DISABLED = (
        '\n[FAILURE]: TLS expected to be DISABLED on {device}, but "TLS is'
        ' disabled" log was not found.'
    )

    def setup_class(self):
        super().setup_class()
        self.adb_devices = {}

        # Setup Foo VM (Device 1)
        foo_device = self.get_device('device1').adb()
        self.set_sys_property(
            foo_device, self.SYS_PROP_LOG_TAG, self.LOG_LEVEL_VERBOSE
        )
        self.set_sys_property(
            foo_device, self.SYS_PROP_ORCH_PATH, self.SYS_PROP_ORCH_PATH_FOO
        )
        foo_device.reboot_device_and_verify_logcat()
        self.adb_devices['foo_device'] = foo_device

        # Setup Bar VM (Device 2)
        bar_device = self.get_device('device2').adb()
        self.set_sys_property(
            bar_device, self.SYS_PROP_LOG_TAG, self.LOG_LEVEL_VERBOSE
        )
        self.set_sys_property(
            bar_device, self.SYS_PROP_ORCH_PATH, self.SYS_PROP_ORCH_PATH_BAR
        )
        bar_device.reboot_device_and_verify_logcat()
        self.adb_devices['bar_device'] = bar_device

    def teardown_class(self):
        logging.info('Custom CUJ31 test class teardown')
        self.clear_all_devices()
        super().teardown_class()

    def set_sys_property(self, adb_device, sys_property, value):
        """Set the system property."""
        adb_device.execute_shell_command(f'setprop {sys_property} {value}')

    @parameterized.named_parameters(
        {
            'testcase_name': 'foo',
            'device_name': 'foo_device',
            'package_name': 'com.android.sdv.sample.foo',
            'bundle_name': 'ServiceBundleFoo',
        },
        {
            'testcase_name': 'bar',
            'device_name': 'bar_device',
            'package_name': 'com.android.sdv.sample.bar',
            'bundle_name': 'ServiceBundleBar',
        },
    )
    def test_service_bundle_started(
        self, device_name, package_name, bundle_name
    ):
        # Verify the specific service bundle was started by the lifecycle manager
        qin = f'{package_name}.{bundle_name}/instance'
        cuj_utils.wait_and_verify_service_bundle_state(
            self.adb_devices[device_name],
            qin=qin,
            expected_state='STARTED',
            assert_msg=self.ERROR_MESSAGE_BUNDLE_NOT_STARTED.format(
                bundle_name=bundle_name
            ),
        )

    @parameterized.named_parameters(
        {'testcase_name': 'foo_device', 'device_name': 'foo_device'},
        {'testcase_name': 'bar_device', 'device_name': 'bar_device'},
    )
    def test_tls_disabled(self, device_name):
        # TODO(b/481205311, b/405062569): Improve TLS verification using TShark.
        # Verify that TLS is disabled on the device
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_devices[device_name],
            grep_text=self.TLS_DISABLED_TEXT,
            assert_msg=self.ERROR_MESSAGE_TLS_NOT_DISABLED.format(
                device=device_name
            ),
        )


if __name__ == '__main__':
    sdv_test_runner.run()
