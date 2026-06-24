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

"""E2E Orchestrator test for verifying that after a VM shutdowns and is started again (such as after a reboot or crash), then the custom mode publishers get unregistered and registers again.

After registration, all new custom mode publications should be received by other
VMs.

Tests is on two SDV VM
"""

import logging
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.verification import polling


class SdvE2EOrchestrationUnregistersReconnectsCustomModeTest(
    sdv_base_test.SdvBaseTestClass
):
    SAMPLE_VM_1_PROCESS_NAME = 'custom_mode_process_vm_1'
    SAMPLE_VM_2_PROCESS_NAME = 'custom_mode_process_vm_2'
    START_CUSTOM_MODES_SAMPLE_COMMAND = (
        'su root orch_custom_mode_sample {mode_name} {state}'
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
        logging.info(
            'Set Up Orchestration Unregisters Reconnects Custom Modes Test'
        )

        self.sdv_device_vm1 = self.get_device('device1').adb()
        self.sdv_device_vm2 = self.get_device('device2').adb()

        # Reboot devices to get access to logs
        self.sdv_device_vm1.reboot_device()
        self.sdv_device_vm2.reboot_device()

        self._wait_for_subscription(self.sdv_device_vm1, 'VM1')
        self._wait_for_subscription(self.sdv_device_vm2, 'VM2')

    def setup_test(self):
        super().setup_test()
        # Make sure we start the test with clean logcat
        self.sdv_device_vm1.clear_logcat()
        self.sdv_device_vm2.clear_logcat()

    def _wait_for_subscription(self, sdv_device, vm_name):
        sdv_device.wait_for_device_online()

        # Wait until VM has initialised correctly by checking custom modes subscription.
        polling.wait_and_verify_expected_logs(
            sdv_device=sdv_device,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUBSCRIBED_CUSTOM_MODE_LOGCAT_TEXT,
            assert_msg=f'{vm_name} did not subscribe to custom modes',
        )

    def _run_reconnect_test(
        self,
        reboot_device,
        other_device,
        reboot_process_name,
        other_process_name,
        reboot_vm_name,
        other_vm_name,
    ):
        # We want to check that cross-VM communication for custom modes keeps working after one VM has shutdown and starts again.
        # So the first step for the test is rebooting one VM and then checking that custom modes communication works in both directions.
        reboot_device.reboot_device()
        self._wait_for_subscription(reboot_device, reboot_vm_name)

        # Send custom mode in rebooted VM
        reboot_device.execute_shell_command_in_subprocess(
            reboot_process_name,
            self.START_CUSTOM_MODES_SAMPLE_COMMAND.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.OFF_COMMAND
            ),
        )
        # Verify that the custom mode is still received by both VMs
        polling.wait_and_verify_expected_logs(
            sdv_device=reboot_device,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.OFF_COMMAND
            ),
            assert_msg=(
                f'{reboot_vm_name} did not enforce {self.CUSTOM_MODE_COMMAND}'
                ' OFF custom mode'
            ),
        )
        polling.wait_and_verify_expected_logs(
            sdv_device=other_device,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.OFF_COMMAND
            ),
            assert_msg=(
                f'{other_vm_name} did not enforce {self.CUSTOM_MODE_COMMAND}'
                ' OFF custom mode'
            ),
        )

        # Send custom mode in other VM
        other_device.execute_shell_command_in_subprocess(
            other_process_name,
            self.START_CUSTOM_MODES_SAMPLE_COMMAND.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.ON_COMMAND
            ),
        )
        # Verify that the custom mode is still received by both VMs
        polling.wait_and_verify_expected_logs(
            sdv_device=reboot_device,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.ON_COMMAND
            ),
            assert_msg=(
                f'{reboot_vm_name} did not enforce {self.CUSTOM_MODE_COMMAND}'
                ' ON custom mode'
            ),
        )
        polling.wait_and_verify_expected_logs(
            sdv_device=other_device,
            grep_text='sdv_orchestration_agent',
            expected_result=self.SUCCESS_CUSTOM_MODE_LOGCAT_GREP_TEXT_TEMPLATE.format(
                mode_name=self.CUSTOM_MODE_COMMAND, state=self.ON_COMMAND
            ),
            assert_msg=(
                f'{other_vm_name} did not enforce {self.CUSTOM_MODE_COMMAND} ON'
                ' custom mode'
            ),
        )

    def test_orchestration_unregisters_reconnects_custom_modes_vm1_reboot(self):
        logging.info(
            'Start Orchestration Unregisters Reconnects Custom Modes Test - VM1'
            ' Reboot'
        )
        self._run_reconnect_test(
            reboot_device=self.sdv_device_vm1,
            other_device=self.sdv_device_vm2,
            reboot_process_name=self.SAMPLE_VM_1_PROCESS_NAME,
            other_process_name=self.SAMPLE_VM_2_PROCESS_NAME,
            reboot_vm_name='VM1',
            other_vm_name='VM2',
        )
        logging.info(
            'End Orchestration Unregisters Reconnects Custom Modes Test - VM1'
            ' Reboot'
        )

    def test_orchestration_unregisters_reconnects_custom_modes_vm2_reboot(self):
        logging.info(
            'Start Orchestration Unregisters Reconnects Custom Modes Test - VM2'
            ' Reboot'
        )
        self._run_reconnect_test(
            reboot_device=self.sdv_device_vm2,
            other_device=self.sdv_device_vm1,
            reboot_process_name=self.SAMPLE_VM_2_PROCESS_NAME,
            other_process_name=self.SAMPLE_VM_1_PROCESS_NAME,
            reboot_vm_name='VM2',
            other_vm_name='VM1',
        )
        logging.info(
            'End Orchestration Unregisters Reconnects Custom Modes Test - VM2'
            ' Reboot'
        )


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework ( STF )
    sdv_test_runner.run()
