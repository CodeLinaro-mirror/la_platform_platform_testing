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

"""Sample Orchestrator test for verifying the two VMs scenario of custom modes.

Tests is on two SDV VM
"""

import logging
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.verification import polling


class SdvSampleOrchestrationCustomModesTwoVmsTest(
    sdv_base_test.SdvBaseTestClass
):
    SAMPLE_VM_1_PROCESS_NAME = 'custom_mode_process_vm_1'
    SAMPLE_VM_2_PROCESS_NAME = 'custom_mode_process_vm_2'
    START_SAMPLE_CUSTOM_MODE_COMMAND = (
        'orch_custom_mode_sample {mode_name} {state}'
    )
    CUSTOM_MODE_COMMAND = 'E2E-TESTS'
    ON_COMMAND = 'ON'
    OFF_COMMAND = 'OFF'
    SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE = (
        'Finished enforcing mode \'Custom\\("{mode_name}"\\)\' with state'
        ' \'"{state}"\'. successfully'
    )
    SUBSCRIBED_CUSTOM_MODE_LOGCAT_TEXT = (
        'Successfully subscribed for custom modes'
    )

    def setup_class(self):
        super().setup_class()
        self.sdv_device_vm1 = self.get_device('device1').adb()
        self.sdv_device_vm2 = self.get_device('device2').adb()

    def setup_test(self):
        logging.info('Set Up Orchestration Custom Modes Two VMs Test')

        # Parallelize reboots to save time
        self.sdv_device_vm1.reboot_device()
        self.sdv_device_vm2.reboot_device()
        # Wait for both devices to be set up
        self._setup_device(self.sdv_device_vm1, 'VM1')
        self._setup_device(self.sdv_device_vm2, 'VM2')

    def _setup_device(self, sdv_device, vm_name):
        sdv_device.wait_for_device_online()

        # Wait until VM has initialised correctly by checking custom modes subscription.
        polling.wait_and_verify_expected_logs(
            sdv_device=sdv_device,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUBSCRIBED_CUSTOM_MODE_LOGCAT_TEXT,
            assert_msg=f'{vm_name} did not subscribe to custom modes',
        )

    def _verify_vms_received_custom_mode(self, custom_mode_value):
        polling.wait_and_verify_expected_logs(
            sdv_device=self.sdv_device_vm1,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=custom_mode_value
            ),
            assert_msg=(
                f'VM1 did not enforce {self.CUSTOM_MODE_COMMAND}'
                f' {custom_mode_value} custom mode'
            ),
        )
        polling.wait_and_verify_expected_logs(
            sdv_device=self.sdv_device_vm2,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=custom_mode_value
            ),
            assert_msg=(
                f'VM2 did not enforce {self.CUSTOM_MODE_COMMAND}'
                f' {custom_mode_value} custom mode'
            ),
        )

    def test_orchestration_custom_modes_two_vms(self):
        logging.info('Start Orchestration Custom Modes Two VMs Test')

        logging.info(
            'Sending custom mode ON from device:'
            f' {self.sdv_device_vm1.get_device_serial()}'
        )
        # Since the command is blocking, execute it as subprocess
        self.sdv_device_vm1.execute_shell_command_in_subprocess(
            self.SAMPLE_VM_1_PROCESS_NAME,
            self.START_SAMPLE_CUSTOM_MODE_COMMAND.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.ON_COMMAND
            ),
        )
        # Verify CUSTOM_MODE ON mode was received by the two VMs
        self._verify_vms_received_custom_mode(self.ON_COMMAND)

        logging.info(
            'Sending custom mode OFF from device:'
            f' {self.sdv_device_vm2.get_device_serial()}'
        )
        # Since the command is blocking, execute it as subprocess
        self.sdv_device_vm2.execute_shell_command_in_subprocess(
            self.SAMPLE_VM_2_PROCESS_NAME,
            self.START_SAMPLE_CUSTOM_MODE_COMMAND.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.OFF_COMMAND
            ),
        )
        # Verify CUSTOM_MODE OFF mode was received by the two VMs
        self._verify_vms_received_custom_mode(self.OFF_COMMAND)

        logging.info('End SDV Orchestration Custom Modes Two VMs Test')


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework ( STF )
    sdv_test_runner.run()
