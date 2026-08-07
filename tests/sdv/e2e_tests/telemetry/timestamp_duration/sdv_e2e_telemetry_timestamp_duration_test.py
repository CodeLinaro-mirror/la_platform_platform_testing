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

"""SDV Telemetry Timestamp and Duration Test"""

from datetime import datetime, timedelta, timezone
from pathlib import Path

from android.platform.test.flag import RequiresFlagsEnabled
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_test_runner


class SdvE2ETelemetryTimestampDurationTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    METRICS_CONFIG_UUID = 'd1ecd19e-42bc-4da7-99fa-847205015503'
    METRICS_CONFIG_REPORT_NAME = 'time_report'
    METRICS_CONFIG_FILE_NAME = 'timestamp_duration.textproto'

    MESSAGE_BUILDER_CONFIG_UUID = 'd1ecd19e-42bc-4da7-99fa-847205015504'
    MESSAGE_BUILDER_REPORT_NAME = 'time_report_msg'
    MESSAGE_BUILDER_FILE_NAME = 'timestamp_duration_message_builder.textproto'

    @property
    def android_device1(self):
        """Underlying Mobly AndroidDevice for FlagValueProvider / RequiresFlagsEnabled."""
        return self.sdv_device1.adb()._SdvAdb__android_device

    def test_timestamp_and_duration(self):
        simulation_start = self.get_time(self.sdv_device1)

        simulation_result = self.run_simulation(
            device=self.sdv_device1,
            simulation_time=timedelta(seconds=2),
            metrics_config_file_names=[self.METRICS_CONFIG_FILE_NAME],
            max_report_count=1,
            descriptor_protos=self.descriptor_protos,
        )

        simulation_end = self.get_time(self.sdv_device1)

        report = simulation_result.get_report(
            config_uuid=self.METRICS_CONFIG_UUID,
            report_name=self.METRICS_CONFIG_REPORT_NAME,
            report_number=1,
        )

        # ======================================================================
        # Phase 1: Scalar Timestamp Verification (Chronology & Realtime Bounding)
        # ======================================================================
        # Relative chronological ordering across both units
        expects.expect_less(
            report.payload.timestamp_start_us,
            report.payload.timestamp_end_us,
            f'timestamp_start_us ({report.payload.timestamp_start_us}) must'
            ' strictly precede timestamp_end_us'
            f' ({report.payload.timestamp_end_us})',
        )
        expects.expect_less(
            report.payload.timestamp_start_ms,
            report.payload.timestamp_end_ms,
            f'timestamp_start_ms ({report.payload.timestamp_start_ms}) must'
            ' strictly precede timestamp_end_ms'
            f' ({report.payload.timestamp_end_ms})',
        )

        # Unit conversion equivalence (us -> ms)
        expects.expect_almost_equal(
            report.payload.timestamp_start_ms,
            report.payload.timestamp_start_us / 1000.0,
            msg='timestamp_start_ms must equal timestamp_start_us / 1000',
        )
        expects.expect_almost_equal(
            report.payload.timestamp_end_ms,
            report.payload.timestamp_end_us / 1000.0,
            msg='timestamp_end_ms must equal timestamp_end_us / 1000',
        )

        # Bounding against target device wall-clock datetime window
        timestamp_start = datetime.fromtimestamp(
            report.payload.timestamp_start_us / 1_000_000.0, tz=timezone.utc
        )
        expects.expect_greater_equal(
            timestamp_start,
            simulation_start,
            f'Scalar timestamp {timestamp_start} must be >= session start'
            f' {simulation_start}',
        )
        expects.expect_less_equal(
            timestamp_start,
            simulation_end,
            f'Scalar timestamp {timestamp_start} must be <= session end'
            f' {simulation_end}',
        )
        timestamp_end = datetime.fromtimestamp(
            report.payload.timestamp_end_us / 1_000_000.0, tz=timezone.utc
        )
        expects.expect_greater_equal(
            timestamp_end,
            simulation_start,
            f'Scalar timestamp {timestamp_end} must be >= session start'
            f' {simulation_start}',
        )
        expects.expect_less_equal(
            timestamp_end,
            simulation_end,
            f'Scalar timestamp {timestamp_end} must be <= session end'
            f' {simulation_end}',
        )

        # ======================================================================
        # Phase 2: Scalar Duration Verification (Arithmetic & Rounding)
        # ======================================================================
        # Exact integer microsecond duration subtraction
        expected_duration_us = (
            report.payload.timestamp_end_us - report.payload.timestamp_start_us
        )
        expects.expect_equal(
            report.payload.duration_us,
            expected_duration_us,
            msg=(
                f'duration_us ({report.payload.duration_us}) must equal'
                f' subtracted us delta ({expected_duration_us})'
            ),
        )

        # Unit conversion equivalence (us -> ms)
        expects.expect_almost_equal(
            report.payload.duration_ms,
            report.payload.duration_us / 1000.0,
            msg='duration_ms must equal duration_us / 1000',
        )

        duration_s = report.payload.duration_ms / 1000.0
        rounded_duration_s = round(duration_s)
        expects.expect_equal(
            rounded_duration_s,
            1,
            'Expected nominal 1s rounded duration between start_trigger and'
            f' end_trigger, got {rounded_duration_s}',
        )

    @RequiresFlagsEnabled(
        ['com.android.sdv.telemetry.flags.message_builder_node_enabled2'],
        device_name='android_device1',
    )
    def test_timestamp_and_duration_message_builder(self):
        simulation_start = self.get_time(self.sdv_device1)

        simulation_result = self.run_simulation(
            device=self.sdv_device1,
            simulation_time=timedelta(seconds=2),
            metrics_config_file_names=[self.MESSAGE_BUILDER_FILE_NAME],
            max_report_count=1,
            descriptor_protos=self.message_builder_descriptor_protos,
        )

        simulation_end = self.get_time(self.sdv_device1)

        report = simulation_result.get_report(
            config_uuid=self.MESSAGE_BUILDER_CONFIG_UUID,
            report_name=self.MESSAGE_BUILDER_REPORT_NAME,
            report_number=1,
        )

        # ======================================================================
        # Phase 3: Protobuf Message Verification (Message Builder Node)
        # ======================================================================
        timestamp_start_msg = report.payload.timestamp_start_msg.ToDatetime(
            tzinfo=timezone.utc
        )
        expects.expect_greater_equal(
            timestamp_start_msg,
            simulation_start,
            f'Timestamp proto {timestamp_start_msg} must be >= session start'
            f' {simulation_start}',
        )
        expects.expect_less_equal(
            timestamp_start_msg,
            simulation_end,
            f'Timestamp proto {timestamp_start_msg} must be <= session end'
            f' {simulation_end}',
        )
        timestamp_end_msg = report.payload.timestamp_end_msg.ToDatetime(
            tzinfo=timezone.utc
        )
        expects.expect_greater_equal(
            timestamp_end_msg,
            simulation_start,
            f'Timestamp proto {timestamp_end_msg} must be >= session start'
            f' {simulation_start}',
        )
        expects.expect_less_equal(
            timestamp_end_msg,
            simulation_end,
            f'Timestamp proto {timestamp_end_msg} must be <= session end'
            f' {simulation_end}',
        )
        expects.expect_less(
            timestamp_start_msg,
            timestamp_end_msg,
            f'Timestamp proto start {timestamp_start_msg} must precede end'
            f' {timestamp_end_msg}',
        )

        duration_msg = report.payload.duration_msg.ToTimedelta()
        expects.expect_equal(
            round(duration_msg.total_seconds()),
            1,
            f'Unexpected duration_msg: {duration_msg}',
        )

        # Verify structural normalization of protobuf nanos fields
        expects.expect_less(
            report.payload.timestamp_end_msg.nanos,
            1_000_000_000,
            (
                'Protobuf Timestamp nanos field must be normalized (<'
                ' 1,000,000_000)'
            ),
        )
        expects.expect_greater_equal(
            report.payload.timestamp_end_msg.nanos,
            0,
            'Protobuf Timestamp nanos field must be non-negative',
        )
        expects.expect_less(
            report.payload.duration_msg.nanos,
            1_000_000_000,
            (
                'Protobuf Duration nanos field must be normalized (<'
                ' 1,000,000_000)'
            ),
        )
        expects.expect_greater_equal(
            report.payload.duration_msg.nanos,
            0,
            'Protobuf Duration nanos field must be non-negative',
        )

    def teardown_class(self):
        self.sdv_device1.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, self.original_authz_enable
        )
        super().teardown_class()

    def setup_class(self):
        super().setup_class()

        self.sdv_device1 = self.get_device('device1')

        self.original_authz_enable = self.sdv_device1.adb().prop.get(
            SdvDeviceProperty.AUTHZ_ENABLE
        )
        self.sdv_device1.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, 'permissions_only'
        )

        self.sdv_device1.adb().root_device()

        self.descriptor_protos = parse_descriptor_protos(
            Path(self.METRICS_CONFIG_FILE_NAME)
        )
        self.message_builder_descriptor_protos = parse_descriptor_protos(
            Path(self.MESSAGE_BUILDER_FILE_NAME)
        )


if __name__ == '__main__':
    sdv_test_runner.run()
