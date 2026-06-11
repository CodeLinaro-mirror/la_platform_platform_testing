from datetime import timedelta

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

"""SDV Sample Telemetry Configurable Publisher Test

Tests Telemetry Configurable Publisher on one SDV VM
"""

from pathlib import Path

from mobly import asserts
from sdv_telemetry_test_execution import telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.test_execution import sdv_test_runner


class SdvSampleTelemetryConfigurablePublisherTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    METRICS_CONFIG_UUID = 'c6005cea-8fde-436a-9f29-c12f06a10c10'
    METRICS_CONFIG_REPORT_NAME = 'SampleReport'
    SIMULATION_SUMMARY_FILE_NAME = f'{METRICS_CONFIG_UUID}_all_reports_for_{METRICS_CONFIG_REPORT_NAME.lower()}.txt'

    CONFIGURABLE_PUBLISHER_COMMAND = 'telemetry_sample_publisher'

    def setup_class(self):
        super().setup_class()

        self.sdv_device = self.get_device('device1')
        self.sdv_device.adb().root_device()

    def test_run_configurable_publisher(self):
        self.sdv_device.adb().log().info('Starting configurable publisher')
        configurable_publisher_log_file = (
            self.sdv_device.adb().execute_shell_command_in_subprocess_log(
                self.CONFIGURABLE_PUBLISHER_COMMAND,
            )
        )

        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=timedelta(seconds=20),
            metrics_config_file_names=['config.textproto'],
            max_report_count=1,
            parse_reports=False,
        )

        self.sdv_device.adb().log().info(
            'Checking status of configurable publisher'
        )
        asserts.assert_true(
            self.sdv_device.adb().is_subprocess_running(
                configurable_publisher_log_file
            ),
            'Configurable publisher should not have exited.'
            f' Log:\n{self.sdv_device.adb().read_file(configurable_publisher_log_file)}',
        )

        actual_result = self.sdv_device.adb().read_file(
            simulation_result.simulation_out_dir
            / self.SIMULATION_SUMMARY_FILE_NAME
        )

        expected_result_regex = (
            r'Metrics config "config[.]textproto", UUID:'
            rf' "{self.METRICS_CONFIG_UUID}"(?s:.*?)'
            rf'Report configuration "{self.METRICS_CONFIG_REPORT_NAME}"(?s:.*?)'
            r'Report #1 created on.*?\n+'
            r'\s*sample_data: \d+'
        )
        asserts.assert_regex(
            actual_result,
            expected_result_regex,
            'Unexpected report summary received.',
        )


if __name__ == '__main__':
    sdv_test_runner.run()
