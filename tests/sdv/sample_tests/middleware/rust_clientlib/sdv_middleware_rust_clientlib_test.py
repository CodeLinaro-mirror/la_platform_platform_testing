# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

"""SDV Middleware Rust Clientlib Integration Test.

Test is based on samples/middleware/rust_clientlib/README.md.

Verifies:
 * Communication between rust_clientlib Consumer and Producer.
 * Cross-VM RPC requests and responses.
 * Cross-VM Pub/Sub messages.
"""

import logging

from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.verification import polling


class SdvMiddlewareRustClientlibTest(sdv_base_test.SdvBaseTestClass):

    def setup_class(self):
        super().setup_class()
        # Instance 1 (IVI) and Instance 2 (Core)
        self.adb_device_ivi = self.get_device('device1').adb()
        self.adb_device_core = self.get_device('device2').adb()

    def log_enter(self):
        logging.info(
            f'{self.get_suite_name()} :: Start test'
            f' {self.current_test_info.name}'
        )

    def log_exit(self):
        logging.info(
            f'{self.get_suite_name()} :: Finished test'
            f' {self.current_test_info.name}'
        )

    def setup_test(self):
        super().setup_test()
        # Restart the devices between tests so the producer from the previous test is not active
        self.adb_device_core.reboot_device_and_verify_logcat()
        self.adb_device_ivi.reboot_device_and_verify_logcat()

        # Clear logcat before each test to avoid matching old logs
        self.adb_device_core.execute_shell_command('logcat -c')
        self.adb_device_ivi.execute_shell_command('logcat -c')

    def teardown_test(self):
        # Stop the services to avoid conflicts between tests
        self.adb_device_ivi.execute_shell_command(
            'stop sdv_mw_native_rs_producer'
        )
        self.adb_device_core.execute_shell_command(
            'stop sdv_mw_native_rs_consumer'
        )
        self.adb_device_ivi.execute_shell_command(
            'stop sdv_mw_native_rs_consumer'
        )
        self.adb_device_core.execute_shell_command(
            'sdv_service_bundle stop'
            ' local-vm:com.android.sdv.samples.mw.rs.Producer/default'
        )
        super().teardown_test()

    def test_consumer_native_core_and_producer_native_ivi(self):
        """Test Run 1: Consumer (Native on Core) + Producer (Native on IVI)"""
        self.log_enter()

        # Start Producer on IVI (Device 2)
        self.adb_device_ivi.execute_shell_command(
            'start sdv_mw_native_rs_producer'
        )

        # Start Consumer on Core (Device 1)
        self.adb_device_core.execute_shell_command(
            'start sdv_mw_native_rs_consumer'
        )

        self.verify_communication(
            consumer_device=self.adb_device_core,
            producer_device=self.adb_device_ivi,
        )
        self.log_exit()

    def test_consumer_native_ivi_and_producer_sb_core(self):
        """Test Run 2: Consumer (Native on IVI) + Producer (Service Bundle on Core)"""
        self.log_enter()

        # Start Producer as service bundle on Core (Device 1)
        self.adb_device_core.execute_shell_command(
            'sdv_service_bundle start'
            ' local-vm:com.android.sdv.samples.mw.rs.Producer/default'
        )

        # Start Consumer on IVI (Device 2)
        self.adb_device_ivi.execute_shell_command(
            'start sdv_mw_native_rs_consumer'
        )

        self.verify_communication(
            consumer_device=self.adb_device_ivi,
            producer_device=self.adb_device_core,
        )
        self.log_exit()

    def verify_communication(self, consumer_device, producer_device):
        # Logs as described in the README
        pub_message_producer = 'Publishing on SampleData#SAMPLE_TOPIC'
        pub_message_consumer = 'Received message on SampleData#SAMPLE_TOPIC'

        rpc_request_producer = (
            'Received request on Producer/SampleService: EchoRequest'
        )
        rpc_response_consumer = (
            'Received response on Consumer/SampleService: EchoResponse'
        )

        # Wait for RPC Request on Producer
        polling.wait_and_verify_expected_logs(
            sdv_device=producer_device,
            grep_text=rpc_request_producer,
            assert_msg='[FAILURE]: Producer expected to receive RPC request',
        )

        # Wait for RPC Response on Consumer
        polling.wait_and_verify_expected_logs(
            sdv_device=consumer_device,
            grep_text=rpc_response_consumer,
            assert_msg='[FAILURE]: Consumer expected to receive RPC response',
        )

        # Wait for Publishing on Producer
        polling.wait_and_verify_expected_logs(
            sdv_device=producer_device,
            grep_text=pub_message_producer,
            assert_msg='[FAILURE]: Producer expected to publish message',
        )

        # Wait for Receiving message on Consumer
        polling.wait_and_verify_expected_logs(
            sdv_device=consumer_device,
            grep_text=pub_message_consumer,
            assert_msg='[FAILURE]: Consumer expected to receive message',
        )


if __name__ == '__main__':
    sdv_test_runner.run()
