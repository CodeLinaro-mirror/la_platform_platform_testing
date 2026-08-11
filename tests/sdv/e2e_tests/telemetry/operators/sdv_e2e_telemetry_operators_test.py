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

"""E2E Test to validate operators used in Telemetry Service expression evaluations"""

from datetime import timedelta
from pathlib import Path

from android.platform.test.flag import RequiresFlagsEnabled
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_test_runner


class SdvE2ETelemetryOperatorsTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    SIMULATION_TIME = timedelta(seconds=2)

    _METRICS_CONFIG_UUID = "f910f4ef-573f-40c6-b75e-289ce8f67b1d"
    _SUBSCRIPT_METRICS_CONFIG_UUID = "f910f4ef-573f-40c6-b75e-289ce8f67b1e"
    _MESSAGE_BUILDER_METRICS_CONFIG_UUID = (
        "f910f4ef-573f-40c6-b75e-289ce8f67b1f"
    )

    _METRICS_CONFIG_FILE_NAME = "operators_metrics_config.textproto"
    _SUBSCRIPT_METRICS_CONFIG_FILE_NAME = (
        "operators_subscript_metrics_config.textproto"
    )
    _MESSAGE_BUILDER_METRICS_CONFIG_FILE_NAME = (
        "operators_message_builder_metrics_config.textproto"
    )
    _METRICS_PUBLISHER_FILE_NAME = "operators_publisher.textproto"

    @property
    def android_device(self):
        """Underlying Mobly AndroidDevice for FlagValueProvider / RequiresFlagsEnabled."""
        return self.sdv_device.adb()._SdvAdb__android_device

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")

        self.original_authz_enable = self.sdv_device.adb().prop.get(
            SdvDeviceProperty.AUTHZ_ENABLE
        )

        self.sdv_device.adb().root_device()
        self.sdv_device.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, "permissions_only"
        )

        self.descriptor_protos = parse_descriptor_protos(
            Path(self._METRICS_CONFIG_FILE_NAME)
        )
        self.subscript_descriptor_protos = parse_descriptor_protos(
            Path(self._SUBSCRIPT_METRICS_CONFIG_FILE_NAME)
        )
        self.message_builder_descriptor_protos = parse_descriptor_protos(
            Path(self._MESSAGE_BUILDER_METRICS_CONFIG_FILE_NAME)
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

    def test_operators(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=self.SIMULATION_TIME,
            metrics_config_file_names=[self._METRICS_CONFIG_FILE_NAME],
            publisher_config_file_names=[self._METRICS_PUBLISHER_FILE_NAME],
            descriptor_protos=self.descriptor_protos,
        )

        self._validate_integer_report(simulation_result)
        self._validate_float_report(simulation_result)
        self._validate_boolean_report(simulation_result)

    @RequiresFlagsEnabled(
        [
            "com.android.sdv.telemetry.flags.array_subscript_enabled2",
        ],
        device_name="android_device",
    )
    def test_subscript_operators(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=self.SIMULATION_TIME,
            metrics_config_file_names=[
                self._SUBSCRIPT_METRICS_CONFIG_FILE_NAME
            ],
            publisher_config_file_names=[self._METRICS_PUBLISHER_FILE_NAME],
            descriptor_protos=self.subscript_descriptor_protos,
        )

        self._validate_integer_list_report(simulation_result)
        self._validate_subscript_msg_report(simulation_result)

    @RequiresFlagsEnabled(
        [
            "com.android.sdv.telemetry.flags.message_builder_node_enabled2",
        ],
        device_name="android_device",
    )
    def test_message_builder_operators(self):
        simulation_result = self.run_simulation(
            device=self.sdv_device,
            simulation_time=self.SIMULATION_TIME,
            metrics_config_file_names=[
                self._MESSAGE_BUILDER_METRICS_CONFIG_FILE_NAME
            ],
            descriptor_protos=self.message_builder_descriptor_protos,
        )

        self._validate_message_builder_report(simulation_result)

    def _validate_integer_report(self, simulation_result):
        # Load and Decode Report
        report = simulation_result.get_report(
            config_uuid=self._METRICS_CONFIG_UUID,
            report_name="integer_report",
            report_number=1,
        )

        # value of integer
        expects.expect_equal(
            report.payload.integer, 30, "Unexpected value of integer"
        )

        # Relational operators
        # integer == 30.0
        expects.expect_equal(
            report.payload.relational_equal,
            True,
            "Unexpected evaluation of operator 'Equal'",
        )
        # integer != 30
        expects.expect_equal(
            report.payload.relational_not_equal,
            False,
            "Unexpected evaluation of operator 'Not Equal'",
        )
        # integer > 30
        expects.expect_equal(
            report.payload.relational_greater_than,
            False,
            "Unexpected evaluation of operator 'Greater'",
        )
        # 30 >= integer
        expects.expect_equal(
            report.payload.relational_greater_equal_than,
            True,
            "Unexpected evaluation of operator 'Greater or Equal'",
        )
        # integer < 30
        expects.expect_equal(
            report.payload.relational_less_than,
            False,
            "Unexpected evaluation of operator 'Less'",
        )
        # integer <= 30
        expects.expect_equal(
            report.payload.relational_less_equal_than,
            True,
            "Unexpected evaluation of operator 'Less or Equal'",
        )

        # Arithmetic operators
        # integer + 2.5
        expects.expect_equal(
            report.payload.arithmetic_add,
            32.5,
            "Unexpected evaluation of operator 'Add'",
        )
        # 10 - integer
        expects.expect_equal(
            report.payload.arithmetic_subtract,
            -20,
            "Unexpected evaluation of operator 'Subtract'",
        )
        # 7 * integer
        expects.expect_equal(
            report.payload.arithmetic_multiply,
            210,
            "Unexpected evaluation of operator 'Multiply'",
        )
        # integer / 20
        expects.expect_equal(
            report.payload.arithmetic_divide,
            1.5,
            "Unexpected evaluation of operator 'Divide'",
        )
        # -integer
        expects.expect_equal(
            report.payload.arithmetic_unary_minus,
            -30,
            "Unexpected evaluation of operator 'Unary Minus'",
        )
        # integer % 7
        expects.expect_equal(
            report.payload.arithmetic_modulo_trunc,
            2,
            "Unexpected evaluation of operator 'Modulo Trunc'",
        )
        # -42 % (-integer)
        expects.expect_equal(
            report.payload.arithmetic_modulo_trunc_negative,
            -12,
            "Unexpected evaluation of operator 'Modulo Trunc' with negative"
            " arguments",
        )
        # integer ** 2
        expects.expect_equal(
            report.payload.arithmetic_power_2,
            900,
            "Unexpected evaluation of operator 'Power' with exponent 2",
        )
        # integer ** 1.5
        expects.expect_equal(
            round(report.payload.arithmetic_power_1_5, 2),
            164.32,
            "Unexpected evaluation of operator 'Power' with exponent 1.5",
        )
        # integer ** (-1)
        expects.expect_equal(
            round(report.payload.arithmetic_power_minus_1, 3),
            0.033,
            "Unexpected evaluation of operator 'Power' with exponent -1",
        )
        # abs(integer)
        expects.expect_equal(
            report.payload.arithmetic_absolute_positive,
            30,
            "Unexpected evaluation of operator 'Absolute' with positive"
            " argument",
        )
        # abs(-integer)
        expects.expect_equal(
            report.payload.arithmetic_absolute_negative,
            30,
            "Unexpected evaluation of operator 'Absolute' with negative"
            " argument",
        )

    def _validate_integer_list_report(self, simulation_result):
        # Load and Decode Report
        report = simulation_result.get_report(
            config_uuid=self._SUBSCRIPT_METRICS_CONFIG_UUID,
            report_name="integer_list_report",
            report_number=1,
        )

        # value of integer_list
        expects.expect_equal(
            report.payload.integer_list,
            [30],
            "Unexpected value of integer_list",
        )
        # contains(integer_list, 30)
        expects.expect_equal(
            report.payload.relational_contains_30,
            True,
            "Unexpected evaluation of operator 'Contains' with argument 30",
        )
        # contains(integer_list, 30.0)
        expects.expect_equal(
            report.payload.relational_contains_30_0,
            False,
            "Unexpected evaluation of operator 'Contains' with argument 30.0",
        )
        # contains(integer_list, 10)
        expects.expect_equal(
            report.payload.relational_contains_10,
            False,
            "Unexpected evaluation of operator 'Contains' with argument 10",
        )
        # doesnotcontain(integer_list, 30)
        expects.expect_equal(
            report.payload.relational_does_not_contain,
            False,
            "Unexpected evaluation of operator 'Does Not Contain'",
        )
        # allequal(integer_list, 30)
        expects.expect_equal(
            report.payload.relational_all_equal_to,
            True,
            "Unexpected evaluation of operator 'All Equal'",
        )
        # length(integer_list)
        expects.expect_equal(
            report.payload.length,
            1,
            "Unexpected evaluation of operator 'Length'",
        )
        # integer_list[-1]
        expects.expect_equal(
            report.payload.subscript,
            30,
            "Unexpected evaluation of operator 'Subscript'",
        )

    def _validate_float_report(self, simulation_result):
        # Load and Decode Report
        report = simulation_result.get_report(
            config_uuid=self._METRICS_CONFIG_UUID,
            report_name="float_report",
            report_number=1,
        )

        # value of float
        expects.expect_equal(
            report.payload.float, 30.5, "Unexpected value of float"
        )

        # Rounding operators
        # floor(float)
        expects.expect_equal(
            report.payload.rounding_floor,
            30,
            "Unexpected evaluation of operator 'Floor'",
        )
        # round(float)
        expects.expect_equal(
            report.payload.rounding_round,
            31,
            "Unexpected evaluation of operator 'Round'",
        )
        # ceil(float)
        expects.expect_equal(
            report.payload.rounding_ceil,
            31,
            "Unexpected evaluation of operator 'Ceil'",
        )

    def _validate_boolean_report(self, simulation_result):
        # Load and Decode Report
        report = simulation_result.get_report(
            config_uuid=self._METRICS_CONFIG_UUID,
            report_name="boolean_report",
            report_number=1,
        )

        # value of boolean
        expects.expect_equal(
            report.payload.boolean, True, "Unexpected value of boolean"
        )

        # Logical Operators
        # NOT boolean
        expects.expect_equal(
            report.payload.logical_not_true,
            False,
            "Unexpected evaluation of `NOT true`",
        )
        # NOT (NOT boolean)
        expects.expect_equal(
            report.payload.logical_not_false,
            True,
            "Unexpected evaluation of `NOT false`",
        )
        # In the metrics configuration, expressions below are defined using `boolean` message field as True, and `!boolean` as False
        # true AND true
        expects.expect_equal(
            report.payload.logical_and_true_true,
            True,
            "Unexpected evaluation of `true AND true`",
        )
        # true AND false
        expects.expect_equal(
            report.payload.logical_and_true_false,
            False,
            "Unexpected evaluation of `true AND false`",
        )
        # false AND true
        expects.expect_equal(
            report.payload.logical_and_false_true,
            False,
            "Unexpected evaluation of `false AND true`",
        )
        # false AND false
        expects.expect_equal(
            report.payload.logical_and_false_false,
            False,
            "Unexpected evaluation of `false AND false`",
        )
        # true OR true
        expects.expect_equal(
            report.payload.logical_or_true_true,
            True,
            "Unexpected evaluation of `true OR true`",
        )
        # true OR false
        expects.expect_equal(
            report.payload.logical_or_true_false,
            True,
            "Unexpected evaluation of `true OR false`",
        )
        # false OR true
        expects.expect_equal(
            report.payload.logical_or_false_true,
            True,
            "Unexpected evaluation of `false OR true`",
        )
        # false OR false
        expects.expect_equal(
            report.payload.logical_or_false_false,
            False,
            "Unexpected evaluation of `false OR false`",
        )
        # true XOR true
        expects.expect_equal(
            report.payload.logical_xor_true_true,
            False,
            "Unexpected evaluation of `true XOR true`",
        )
        # true XOR false
        expects.expect_equal(
            report.payload.logical_xor_true_false,
            True,
            "Unexpected evaluation of `true XOR false`",
        )
        # false XOR true
        expects.expect_equal(
            report.payload.logical_xor_false_true,
            True,
            "Unexpected evaluation of `false XOR true`",
        )
        # false XOR false
        expects.expect_equal(
            report.payload.logical_xor_false_false,
            False,
            "Unexpected evaluation of `false XOR false`",
        )

    def _validate_subscript_msg_report(self, simulation_result):
        report = simulation_result.get_report(
            config_uuid=self._SUBSCRIPT_METRICS_CONFIG_UUID,
            report_name="subscript_msg_report",
            report_number=1,
        )
        expects.expect_equal(
            report.payload.value, 42, "Unexpected value of subscript_msg_report"
        )

    def _validate_message_builder_report(self, simulation_result):
        # Load and Decode Report
        report = simulation_result.get_report(
            config_uuid=self._MESSAGE_BUILDER_METRICS_CONFIG_UUID,
            report_name="message_builder_report",
            report_number=1,
        )

        # value of nested_msg.val (set from integer constant expression node 0 which is 30)
        expects.expect_equal(
            report.payload.nested_msg.val,
            30,
            "Unexpected value of nested_msg.val constructed by"
            " MessageBuilderNode",
        )


if __name__ == "__main__":
    sdv_test_runner.run()
