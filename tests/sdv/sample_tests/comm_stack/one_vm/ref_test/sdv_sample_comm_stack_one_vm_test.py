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

"""SDV CommStack - One VM - Reference Test"""

from mobly import asserts
import logging
import helper
from sdv_perfetto import perfetto_collector
from sdv_test_fw.verification import polling
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvSampleCommStackOneVMTest(sdv_base_test.SdvBaseTestClass):

  def setup_class(self):
    super().setup_class()
    self.sdv_device = self.get_device('device1').adb()
    self.perfetto_collector = perfetto_collector.PerfettoCollector(
        device=self.sdv_device
    )
    # TODO(b/395067075): Update test to work with authz enabled
    self.original_authz_value = self.sdv_device.execute_shell_command(
      'getprop sdv.authz.enable'
    )
    logging.info(
      f'Saving original sdv.authz.enable value: {self.original_authz_value}'
    )
    self.sdv_device.execute_shell_command('setprop sdv.authz.enable false')

  def setup_test(self):
    super().setup_test()
    self.perfetto_collector.start_trace()

  def test_comm_stack_reference_test(self):
    logging.info(
        f'{self.get_suite_name()}#{self.current_test_info.name} started'
    )

    for val in range(len(helper.PUBLISHER_QUANTITY)):
      subscriber_quantity = helper.SUBSCRIBER_QUANTITY[val]
      for message_size in helper.MESSAGE_SIZE:
        pub_command = helper.COMM_STACK_PUB_COMMAND.format(message_size, helper.PUBLISHER_QUANTITY[val], helper.INTERVAL_MSEC[val])
        result_pub = self.sdv_device.execute_shell_command_in_subprocess_log(pub_command)

        sub_command = helper.COMM_STACK_SUB_COMMAND.format(subscriber_quantity)
        expected_result = helper.COMM_STACK_SUB_EXPECTED_RESULT.format(subscriber_quantity)

        polling.wait_for_true(
            lambda: helper.is_log_matching(
                expected_result,
                self.sdv_device.execute_shell_command(sub_command)
            ),
            timeout=5,
            assert_msg=(
                f'Expected result : {expected_result} \n'
                f' matching failed. \n'
                f'command was: {sub_command}'
            )
        )

        result_last_message = self.sdv_device.execute_shell_command(
            helper.LAST_MESSAGE_COMMAND
        )

        asserts.assert_true(
            helper.is_log_matching(
                helper.LAST_MESSAGE_EXPECTED_RESULT.format(message_size),
                result_last_message,
            ),
            'Expected result :'
            f' {helper.LAST_MESSAGE_EXPECTED_RESULT.format(message_size)} \n'
            f' matching failed with actual result: {result_last_message} \n'
            f' command was: {helper.LAST_MESSAGE_COMMAND}'
        )

        helper.wait_for_condition(
            lambda: self.sdv_device.read_file(result_pub),
            helper.COMM_STACK_PUB_EXPECTED_RESULT.format(helper.PUBLISHER_QUANTITY[val]),
            error_message=f"Condition not met within timeout. Command was: {pub_command}"
        )
    logging.info(
        f'{self.get_suite_name()}#{self.current_test_info.name} completed'
    )

  def teardown_test(self):
    trace_file_path = self.perfetto_collector.stop_trace(tag='device1')
    helper.export_performance_metrics(
        trace_file_path=trace_file_path,
        output_dir=self.sdv_device.log_path(),
        metrics_name=self.__class__.__name__ + helper.LATENCY_METRIC_POSTFIX,
        built_in_metrics_name=self.get_suite_name() + helper.BUILT_IN_METRICS_POSTFIX
    )
    super().teardown_test()

  def teardown_class(self):
    # TODO(b/395067075): Update test to work with authz enabled
    logging.info('Restoring original sdv.authz.enable settings')
    self.sdv_device.execute_shell_command(
        f'setprop sdv.authz.enable {self.original_authz_value}'
    )
    super().teardown_class()

if __name__ == '__main__':
  # Start Test Execution Using SDV Test Framework
  sdv_test_runner.run()