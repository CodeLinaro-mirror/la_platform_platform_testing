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
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos, shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.test_execution import sdv_test_runner


class SdvSampleTelemetryConfigurablePublisherTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    METRICS_CONFIG_UUID = 'c6005cea-8fde-436a-9f29-c12f06a10c10'
    METRICS_CONFIG_REPORT_NAME = 'SampleReport'

    CONFIGURABLE_PUBLISHER_COMMAND = 'telemetry_sample_publisher'

    def setup_class(self):
        super().setup_class()

        self.sdv_device = self.get_device('device1')
        self.sdv_device.adb().root_device()

        self.descriptor_protos = parse_descriptor_protos(
            Path(
                'sdv_sample_telemetry_configurable_publisher_test_metrics_config.textproto'
            )
        )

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
            descriptor_protos=self.descriptor_protos,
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

        report = simulation_result.get_report(
            self.METRICS_CONFIG_UUID, self.METRICS_CONFIG_REPORT_NAME, 1
        )

        expects.expect_true(
            report.payload.HasField('sample_data'),
            'Expected report to contain sample_data field',
        )


if __name__ == '__main__':
    sdv_test_runner.run()
