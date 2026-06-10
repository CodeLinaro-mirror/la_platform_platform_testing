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
from android.hardware.automotive.vehicle import VehiclePropertyStatus_pb2
from android.hardware.automotive.vehicle import VehiclePropValue_pb2
from google.protobuf import descriptor_pb2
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

    _PROPERTY_VALUES_PATH = _SIMULATION_CONFIG_DIR / "property_values.txt"

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")

        self.sdv_device.adb().root_device()

        metrics_config = self.parse_textproto_metrics_config(
            Path(self._METRICS_CONFIG_FILE_NAME)
        )
        self.descriptor_protos = metrics_config.descriptor_protos

        # Extend metrics config's descriptor protos with vehicle property protos
        for pb2 in [VehiclePropertyStatus_pb2, VehiclePropValue_pb2]:
            fd_proto = descriptor_pb2.FileDescriptorProto()
            pb2.DESCRIPTOR.CopyToProto(fd_proto)
            self.descriptor_protos.append(fd_proto)

    def teardown_test(self):
        # Force stop the property manager client
        self._stop_property_manager_client()

        super().teardown_test()

    def test_vehicle_property(self):
        self.enter_context(self.disable_authz(self.sdv_device))

        # Simulate vehicle property value updates using the CarPropertyManager client.
        self._start_property_manager_client()

        # Run telemetry simulator
        self._run_simulation()

        # Pull and parse 4 reports for HVAC_FAN_SPEED
        fan_speed_reports = self._extract_reports("HvacFanSpeedReport", 4)

        fan_speed_values = [
            report.hvac_fan_speed[0] for report in fan_speed_reports
        ]
        expects.expect_equal(
            fan_speed_values,
            [1, 3, 5, 7],
            "Unexpected report values for property HV_AC_FAN_SPEED",
        )

        # Pull and parse 4 reports for HVAC_AC_ON
        ac_on_reports = self._extract_reports("HvacAcOnReport", 4)
        ac_on_values = [report.hvac_ac_on[0] for report in ac_on_reports]
        expects.expect_equal(
            ac_on_values,
            [0, 1, 0, 1],
            "Unexpected report values for property HVAC_AC_ON",
        )

        # Pull and parse 2 reports for vendor MIXED_TYPE_PROPERTY
        vendor_reports = self._extract_reports("VendorMixedReport", 2)
        expects.expect_equal(
            [
                (
                    vendor_reports[0].mixed_property.string_value,
                    vendor_reports[0].mixed_property.int32_values,
                    vendor_reports[0].mixed_property.float_values,
                    vendor_reports[0].mixed_property_status,
                ),
                (
                    vendor_reports[1].mixed_property.string_value,
                    vendor_reports[1].mixed_property.int32_values,
                    vendor_reports[1].mixed_property.float_values,
                    vendor_reports[1].mixed_property_status,
                ),
            ],
            [
                # default value of this property - the report is generated before the update
                ("MIXED property", [1, 2, 3], [4.5], 0),
                # bool values are represented using 0th element of int32_values
                ("new_string_value", [0, 8, 7], [3.125], 0),
            ],
            "Unexpected report values for property MIXED_TYPE_PROPERTY",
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

    def _extract_reports(self, report_name: str, report_count: int):
        result = []
        for report_number in range(1, report_count + 1):
            report_path = self.pull_report(
                device=self.sdv_device,
                simulator_out_dir=self._SIMULATOR_OUT_DIR,
                config_uuid=self._METRICS_CONFIG_UUID,
                report_name=report_name,
                report_number=report_number,
            )
            report = self.parse_binary_report(report_path)
            report_payload = self.decode_report_payload(
                self.descriptor_protos, report
            )
            result.append(report_payload)
        return result

    def _start_property_manager_client(self):
        # Temporarily exempt the property_manager_client app from background limits
        self.sdv_device.adb().execute_shell_command(
            shlex_join([
                "cmd",
                "deviceidle",
                "tempwhitelist",
                "-d",
                "10000",
                "com.android.sdv.telemetry.tests.vehicle_property",
            ])
        )

        self.sdv_device.adb().execute_shell_command(
            shlex_join([
                "am",
                "start-service",
                "-n",
                "com.android.sdv.telemetry.tests.vehicle_property/.PropertyManagerClient",
                "--es",
                "file_path",
                f"{self._PROPERTY_VALUES_PATH}",
            ])
        )

    def _stop_property_manager_client(self):
        self.sdv_device.adb().execute_shell_command(
            shlex_join([
                "am",
                "force-stop",
                "com.android.sdv.telemetry.tests.vehicle_property",
            ])
        )


if __name__ == "__main__":
    sdv_test_runner.run()
