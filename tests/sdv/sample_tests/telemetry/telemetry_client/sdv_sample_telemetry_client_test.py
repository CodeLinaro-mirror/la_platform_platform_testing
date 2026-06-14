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

"""SDV Sample Telemetry Rust Client Test

Tests Telemetry Rust Client on one SDV VM
"""

from pathlib import Path
from mobly import asserts
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos, shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.test_execution import sdv_test_runner


class SdvSampleTelemetryClientTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    METRICS_CONFIG_UUID = 'd3456cbd-8fde-436a-9f29-c12f06a10c10'
    METRICS_CONFIG_REPORT_NAME = 'report_with_constant'

    def setup_class(self):
        super().setup_class()

        self.sdv_device = self.get_device('device1')
        self.sdv_device.adb().root_device()

        self.descriptor_protos = parse_descriptor_protos(
            Path('metric_config.textproto')
        )

    def test_run_telemetry_rust_client(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=timedelta(seconds=20),
            metrics_config_file_names=['config.textproto'],
            max_report_count=1,
            descriptor_protos=self.descriptor_protos,
        )

        actual_result = self.sdv_device.adb().grep_from_logcat(
            self.TELEMETRY_SERVICE_LOG_TAG
        )
        expected_telemetry_service_results = [
            'sdv_telemetry: getMetricsReport:',
            'sdv_telemetry::metrics_config_manager: remove_all_metrics_configs',
            'sdv_telemetry: unregisterApiStatusListener',
            'sdv_telemetry: unregisterMiscStatusListener',
            'sdv_telemetry: unregisterReportReadyListener',
        ]

        for service_result in expected_telemetry_service_results:
            expects.expect_in(
                service_result,
                actual_result,
                f'Actual result "{actual_result}" does not contain expected'
                f' result "{service_result}".',
            )

        report = simulation_result.get_report(
            self.METRICS_CONFIG_UUID, self.METRICS_CONFIG_REPORT_NAME, 1
        )

        expects.expect_equal(
            report.payload.status,
            12345,
            f'Expected status 12345, got {report.payload.status}',
        )


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework
    sdv_test_runner.run()
