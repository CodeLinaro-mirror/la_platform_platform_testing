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

"""SDV E2E Telemetry Vehicle Property Test"""

from datetime import timedelta
from pathlib import Path
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.test_execution import sdv_test_runner


class SdvE2ETelemetryVehiclePropertyTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    _SIMULATION_TIME = timedelta(seconds=5)
    _SIMULATION_CONFIG_DIR = Path("/data/local/tmp/")
    _SIMULATOR_OUT_DIR = Path("/data/local/tmp/out")

    _METRICS_CONFIG_UUID = "22003ed8-a1c6-4315-9cef-b054fa38f565"
    _METRICS_CONFIG_FILE_NAME = "vehicle_property_metrics_config.textproto"
    _METRICS_CONFIG_PATH = _SIMULATION_CONFIG_DIR / _METRICS_CONFIG_FILE_NAME

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")

        self.sdv_device.adb().root_device()

        self.metrics_config = self.parse_textproto_metrics_config(
            Path(self._METRICS_CONFIG_FILE_NAME)
        )

    def test_vehicle_property(self):
        self.enter_context(self.disable_authz(self.sdv_device))

        self.sdv_device.adb().log().info(
            "Setting HVAC_FAN_SPEED property for area ROW_2_CENTER to 4"
        )
        self.sdv_device.adb().execute_shell_command(
            "dumpsys android.hardware.automotive.vehicle.IVehicle/default "
            "--set HVAC_FAN_SPEED -a ROW_2_CENTER -i 4"
        )

        self._run_simulation()

        # Pull and read the report for HVAC_FAN_SPEED
        fan_report_path = self.pull_report(
            device=self.sdv_device,
            simulator_out_dir=self._SIMULATOR_OUT_DIR,
            config_uuid=self._METRICS_CONFIG_UUID,
            report_name="HvacFanSpeedReport",
            report_number=1,
        )
        fan_report = self.parse_binary_report(fan_report_path)
        fan_report_payload = self.decode_report_payload(
            self.metrics_config.descriptor_protos, fan_report
        )
        expects.expect_equal(
            fan_report_payload.hvac_fan_speed,
            [4],
            "Unexpected hvac_fan_speed report value",
        )

    def _run_simulation(self):
        self.sdv_device.adb().log().info("Starting Simulator")
        self.sdv_device.adb().execute_shell_command(
            self._get_simulator_command(self.sdv_device)
        )
        self.sdv_device.adb().log().info("Simulation finished")

    def _get_simulator_command(self, device: sdv_device.SdvDevice) -> str:
        cd_command = shlex_join(["cd", str(self._SIMULATION_CONFIG_DIR)])
        simulator_command = shlex_join([
            self.get_simulator_binary(device),
            "--max-simulation-time",
            f"seconds:{self._SIMULATION_TIME.total_seconds()}",
            "telemetry-client",
            "--metrics-configs",
            str(self._METRICS_CONFIG_PATH),
            "--output-directory",
            str(self._SIMULATOR_OUT_DIR),
        ])
        return f"{cd_command} && {simulator_command}"


if __name__ == "__main__":
    sdv_test_runner.run()
