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

"""E2E Test to test all Metrics Config Aggregations"""

from datetime import timedelta
from pathlib import Path
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos, shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_test_runner


class SdvE2ETelemetryAggregationTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    SIMULATION_TIME = timedelta(seconds=1)

    METRICS_CONFIG_UUID = 'be6bf4a0-4cc1-46ca-91c0-da43db3f0c90'

    _METRICS_CONFIG_FILE_NAME = 'aggregations.textproto'
    _REPORT_NAME = 'aggregation_report'

    _METRICS_PUBLISHER_FILE_NAME = 'speed_publisher.textproto'

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device('device1')

        self.original_authz_enable = self.sdv_device.adb().prop.get(
            SdvDeviceProperty.AUTHZ_ENABLE
        )
        self.sdv_device.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, 'permissions_only'
        )

        self.sdv_device.adb().root_device()
        self.descriptor_protos = parse_descriptor_protos(
            Path(self._METRICS_CONFIG_FILE_NAME)
        )

    def teardown_class(self):
        # Custom teardown here
        self.sdv_device.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, self.original_authz_enable
        )
        super().teardown_class()

    def setup_test(self):
        super().setup_test()

        # Custom setup here

    def teardown_test(self):
        # Custom teardown here

        super().teardown_test()

    def test_aggregations(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=self.SIMULATION_TIME,
            metrics_config_file_names=[self._METRICS_CONFIG_FILE_NAME],
            publisher_config_file_names=[self._METRICS_PUBLISHER_FILE_NAME],
            descriptor_protos=self.descriptor_protos,
        )

        reports = simulation_result.get_reports(
            self.METRICS_CONFIG_UUID, self._REPORT_NAME, expected_count=2
        )

        # Verify Report 1 (empty)
        absent_fields = [
            'meters_per_hour',
            'max_meters_per_hour',
            'min_meters_per_hour',
            'avg_meters_per_hour',
            'stddev_meters_per_hour',
            'delta_meters_per_hour',
        ]
        for field in absent_fields:
            expects.expect_false(
                reports[1].payload.HasField(field), f'Unexpected field: {field}'
            )

        # Technically, `vec_meters_per_hour` should also not be present, but
        # it's a repeated field which can't be checked with `HasField`.
        expects.expect_equal(
            reports[1].payload.vec_meters_per_hour,
            [],
            'Unexpected value for vec_meters_per_hour',
        )
        expects.expect_true(
            reports[1].payload.HasField('count_meters_per_hour'),
            'Field count_meters_per_hour should be present',
        )
        expects.expect_equal(
            reports[1].payload.count_meters_per_hour,
            0,
            'Unexpected value for count_meters_per_hour',
        )
        expects.expect_true(
            reports[1].payload.HasField('sum_meters_per_hour'),
            'Field sum_meters_per_hour should be present',
        )
        expects.expect_equal(
            reports[1].payload.sum_meters_per_hour,
            0,
            'Unexpected value for sum_meters_per_hour',
        )

        # Verify Report 2
        expected_values = {
            'meters_per_hour': -20.0,
            'vec_meters_per_hour': [30.0, 10.0, -10.0, -20.0],
            'max_meters_per_hour': 30.0,
            'min_meters_per_hour': -20.0,
            'avg_meters_per_hour': 2.5,
            'count_meters_per_hour': 4,
            'sum_meters_per_hour': 10,
            'delta_meters_per_hour': -10.0,
        }

        for field, expected_val in expected_values.items():
            actual_val = getattr(reports[2].payload, field)
            expects.expect_equal(
                actual_val, expected_val, f'Unexpected value for {field}'
            )

        # Validate stddev separately as it requires rounding
        expects.expect_equal(
            round(reports[2].payload.stddev_meters_per_hour, 2),
            19.20,
            'Unexpected value for stddev_meters_per_hour',
        )


if __name__ == '__main__':
    sdv_test_runner.run()
