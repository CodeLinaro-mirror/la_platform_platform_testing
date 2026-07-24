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

"""SDV CommStack Test Two VM - Topic-Based Ping-Pong Notifications Latency"""

import logging

import helper
from sdv_perfetto import perfetto_trace_processor
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvSampleCommStackTwoVMTopicPingPongTest(sdv_base_test.SdvBaseTestClass):

    def setup_class(self):
        super().setup_class()
        self.sdv_device_1 = self.get_device('device1').adb()
        self.sdv_device_2 = self.get_device('device2').adb()
        # TODO(b/395067075): Update test to work with authz enabled
        self.original_authz_value_d1 = self.sdv_device_1.execute_shell_command(
            'getprop sdv.authz.enable'
        )
        logging.info(
            'Saving d1 original sdv.authz.enable value:'
            f' {self.original_authz_value_d1}'
        )
        self.original_authz_value_d2 = self.sdv_device_2.execute_shell_command(
            'getprop sdv.authz.enable'
        )
        logging.info(
            'Saving d2 original sdv.authz.enable value:'
            f' {self.original_authz_value_d2}'
        )
        self.sdv_device_1.execute_shell_command(
            'setprop sdv.authz.enable false'
        )
        self.sdv_device_2.execute_shell_command(
            'setprop sdv.authz.enable false'
        )

    def test_comm_stack_rust_topic_ping_pong_latency_test(self):
        logging.info(
            f'{self.get_suite_name()}#{self.current_test_info.name} started'
        )

        # TODO(b/395067075): Update test to work with authz enabled
        # We override within the test body so that only this test is affected.
        self.sdv_device_1.execute_shell_command(
            'setprop sdv.authz.enable false'
        )
        self.sdv_device_2.execute_shell_command(
            'setprop sdv.authz.enable false'
        )

        metrics = helper.run_topic_ping_pong_test(
            server_device=self.sdv_device_1,
            client_device=self.sdv_device_2,
            client_cmd_template=helper.RS_TOPIC_PING_PONG_CLIENT_COMMAND,
            server_cmd_template=helper.RS_TOPIC_PING_PONG_SERVER_COMMAND,
            topic_name='benchmark-topic-rs',
            metric_prefix='TopicPingPong',
        )

        if metrics:
            perfetto_trace_processor.export_to_crystalball(
                {
                    __class__.__name__
                    + '#'
                    + 'rust_ping_pong_latency_metrics': metrics
                },
                output_dir=self.sdv_device_2.log_path(),
                test_name=__class__.__name__
                + '#'
                + 'rust_ping_pong_latency_metrics',
                omit_base_name=False,
            )

        logging.info(
            f'{self.get_suite_name()}#{self.current_test_info.name} completed'
        )

    def test_comm_stack_cpp_topic_ping_pong_latency_test(self):
        logging.info(
            f'{self.get_suite_name()}#{self.current_test_info.name} started'
        )

        # TODO(b/395067075): Update test to work with authz enabled
        # We override within the test body so that only this test is affected.
        self.sdv_device_1.execute_shell_command(
            'setprop sdv.authz.enable false'
        )
        self.sdv_device_2.execute_shell_command(
            'setprop sdv.authz.enable false'
        )

        metrics = helper.run_topic_ping_pong_test(
            server_device=self.sdv_device_1,
            client_device=self.sdv_device_2,
            client_cmd_template=helper.CPP_TOPIC_PING_PONG_CLIENT_COMMAND,
            server_cmd_template=helper.CPP_TOPIC_PING_PONG_SERVER_COMMAND,
            topic_name='benchmark-topic-cpp',
            metric_prefix='CppTopicPingPong',
        )

        if metrics:
            perfetto_trace_processor.export_to_crystalball(
                {
                    __class__.__name__
                    + '#'
                    + 'cpp_ping_pong_latency_metrics': metrics
                },
                output_dir=self.sdv_device_2.log_path(),
                test_name=__class__.__name__
                + '#'
                + 'cpp_ping_pong_latency_metrics',
                omit_base_name=False,
            )

        logging.info(
            f'{self.get_suite_name()}#{self.current_test_info.name} completed'
        )

    def teardown_class(self):
        # TODO(b/395067075): Update test to work with authz enabled
        logging.info('Restoring original sdv.authz.enable settings')
        self.sdv_device_1.execute_shell_command(
            f'setprop sdv.authz.enable {self.original_authz_value_d1}'
        )
        self.sdv_device_2.execute_shell_command(
            f'setprop sdv.authz.enable {self.original_authz_value_d2}'
        )
        super().teardown_class()


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework
    sdv_test_runner.run()
