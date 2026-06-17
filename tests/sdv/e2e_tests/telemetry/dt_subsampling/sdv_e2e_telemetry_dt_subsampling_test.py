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

"""SDV E2E Telemetry DT Subsampling Test"""

from datetime import timedelta
from pathlib import Path
from mobly import asserts
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos, shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_test_runner


class SdvE2ETelemetryDTSubsamplingTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    _SIMULATION_TIME = timedelta(seconds=13)
    _METRICS_CONFIG_UUID = "666176b1-66d8-4064-afa6-6e004fc39fac"
    _METRICS_CONFIG_FILE_NAME = "dt_subsampling_metrics_config.textproto"

    _LONGER_INTERVAL_METRICS_CONFIG_UUID = (
        "446b3160-73c2-4bd6-8dbe-2353c0ab72de"
    )
    _LONGER_INTERVAL_METRICS_CONFIG_FILE_NAME = (
        "dt_longer_interval_subsampling_metrics_config.textproto"
    )

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")

        self.original_authz_enable = self.sdv_device.adb().prop.get(
            SdvDeviceProperty.AUTHZ_ENABLE
        )
        self.sdv_device.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, "permissions_only"
        )

        self.sdv_device.adb().root_device()

        self.descriptor_protos = parse_descriptor_protos(
            Path(self._METRICS_CONFIG_FILE_NAME)
        )
        self.longer_interval_descriptor_protos = parse_descriptor_protos(
            Path(self._LONGER_INTERVAL_METRICS_CONFIG_FILE_NAME)
        )

    def teardown_class(self):
        self.sdv_device.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, self.original_authz_enable
        )
        super().teardown_class()

    def setup_test(self):
        super().setup_test()

    def teardown_test(self):
        super().teardown_test()

    def test_dt_subsampling(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=self._SIMULATION_TIME,
            metrics_config_file_names=[self._METRICS_CONFIG_FILE_NAME],
            descriptor_protos=self.descriptor_protos,
        )

        reports = simulation_result.get_reports(
            self._METRICS_CONFIG_UUID,
            "TirePressureReport",
        )
        report_count = len(reports)
        asserts.assert_in(
            report_count,
            [2, 3],
            "Simulation runs for 13s with 5s subsampling interval, only two"
            " or three reports are expected",
        )

        expects.expect_equal(
            reports[1].payload.tire_pressure_fl,
            42,
            "Unexpected report",
        )
        expects.expect_equal(
            reports[2].payload.tire_pressure_fl,
            42,
            "Unexpected report",
        )
        if report_count == 3:
            expects.expect_equal(
                reports[3].payload.tire_pressure_fl,
                42,
                "Unexpected report",
            )

    def test_longer_interval_dt_subsampling(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=self._SIMULATION_TIME,
            metrics_config_file_names=[
                self._LONGER_INTERVAL_METRICS_CONFIG_FILE_NAME
            ],
            descriptor_protos=self.longer_interval_descriptor_protos,
        )

        reports = simulation_result.get_reports(
            self._LONGER_INTERVAL_METRICS_CONFIG_UUID,
            "TirePressureReport",
        )
        report_count = len(reports)

        asserts.assert_in(
            report_count,
            [1, 2],
            "Simulation runs for 13s with 10s subsampling interval, only one"
            " or two reports are expected",
        )

        expects.expect_equal(
            reports[1].payload.tire_pressure_fl,
            42,
            "Unexpected report",
        )

        if report_count == 2:
            expects.expect_equal(
                reports[2].payload.tire_pressure_fl,
                42,
                "Unexpected report",
            )


if __name__ == "__main__":
    sdv_test_runner.run()
