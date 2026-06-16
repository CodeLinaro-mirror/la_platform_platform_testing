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

"""TODO(b/402089309): Migrate the original test and deprecate this test when:

    * adb can be enabled on user build - b/383592250
    * adb and orch configs can be passed by test config to CI/CD - b/403259181

SDV e2e user build basic test.

The test is based on CORE-CUJ catalog and 'CUJ-Core-22' sample.

Verifies:

 * SDV orchestration on VM start-up.
 * Cross-vm receiving message.
 * Cross-vm SDV RPC call request and response.
 * Cross-vm ACLs sharing.
 * Authorization enforcement for Service Discovery, Data Tunnel and RPC server.
"""

import logging
import re
import time

from absl.testing import parameterized
from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvCujCore22UserBuildTest(
    sdv_base_test.SdvBaseTestClass, parameterized.TestCase
):

    LOGCAT_ARGS = (
        '*:F com_android_sdv_sample_foo_ServiceBundleFoo_instance:*'
        ' com_android_sdv_sample_bar_ServiceBundleBar_instance:*'
        ' SdvServiceManagerServer:*'
    )

    # Test Parameters - logcat messages.
    RECEIVED_MESSAGE = 'Received.*FooMessage.*42'
    RPC_REQUEST_RESPONSE = (
        'Request.*GetFooRequest.*2024.*Response.*GetFooResponse.*2024'
    )
    RPC_CLIENT_STREAM_RESPONSE = 'fooClientStream Response: [0-9][0-9]*'
    RPC_SERVER_STREAM_RESPONSE = 'fooServerStream Response: [0-9][0-9]*'

    # Test Parameters - error messages.
    ERROR_MESSAGE_FOO_MESSAGE_GREP = (
        '\n[FAILURE]: Service Bundle expected to send/receive Foo Message.'
    )
    ERROR_MESSAGE_FOO_RPC_GREP = (
        '\n[FAILURE]: Service Bundle expected to call Foo RPC.'
    )
    ERROR_MESSAGE_FOO_RPC_STREAMING_GREP = (
        '\n[FAILURE]: Service Bundle expected to call Foo RPC Streaming.'
    )

    ################################################
    ##            Utility functions.              ##
    ################################################

    def log_enter(self):
        """Unified logging enter test suit."""
        logging.info(
            f'{self.get_suite_name()} :: Start test'
            f' {self.current_test_info.name}'
        )

    def log_exit(self):
        """Unified logging exit test suit."""
        logging.info(
            f'{self.get_suite_name()} :: Finished test'
            f' {self.current_test_info.name}'
        )

    # TODO(b/382058513): migrate to framework implementation `wait_for_logcat` when ready.
    def wait_for_logcat(
        self, sdv_device, grep_text, timeout=30, poll_interval=0.1
    ):
        """Polls the logcat output for a specific text until found or timeout.

        Args:
            grep_text: The text to search for in the logcat output.
            timeout: The maximum time (in seconds) to wait.
            poll_interval: The time (in seconds) between polls.

        Returns:
            True if grep matched at least one logcat output
            False if grep matched no logcat output within the timeout
        """
        deadline = time.perf_counter() + timeout
        while time.perf_counter() < deadline:
            logcat_grep_result = sdv_device.grep_from_logcat(
                grep=grep_text, logcat_args=self.LOGCAT_ARGS
            )
            if logcat_grep_result != '':
                return True
            time.sleep(poll_interval)
        return False

    ################################################
    ##           Assert-like validators.          ##
    ################################################

    def assert_logcat(self, sdv_device, grep_text, assert_msg):
        """Assert-like validator to grep logcat with the `grep_text`.

        Args:
            grep_text: The text to search for in the logcat output.
            assert_msg: The failure assertion message.
        """
        if not self.wait_for_logcat(sdv_device, grep_text):
            logcat_grep_result = sdv_device.grep_from_logcat(
                grep_text, self.LOGCAT_ARGS
            )
            asserts.assert_in(
                grep_text,
                logcat_grep_result,
                assert_msg + '\n {logcat_grep_result}',
            )

    def verify_logs_sequence(self, device_adb, grep_text, extract_fn):
        """Verifies that the sequence of messages in logs is strictly increasing by 1.

        Args:
            device_adb: The SdvAdb object for the device.
            grep_text: The text/regex to search for in logcat.
            extract_fn: A function to extract the sequence number from the log
              line.
        """
        initial_timestamp = device_adb.get_current_device_timestamp()
        logcat_processor = device_adb.advance_logcat()

        n = 1
        messages = []
        while True:
            msg = logcat_processor.nth_message(
                n, grep_text, timestamp=initial_timestamp, regex=True
            )
            if msg is None:
                break
            messages.append(msg)
            n += 1

        if not messages:
            raise AssertionError(f'No logs found matching: {grep_text}')

        previous_val = None
        for msg in messages:
            val = extract_fn(msg)
            if previous_val is not None:
                if val != previous_val + 1:
                    raise AssertionError(
                        f'Sequence broken: expected {previous_val + 1}, got'
                        f' {val}. Log: {msg}'
                    )
            previous_val = val

    def verify_logs_streaming_rpc(self):
        """Verify logs for Streaming RPC and check sequence."""
        # Verify Server Streaming on Client Device
        self.assert_logcat(
            sdv_device=self.bar_adb_devices,
            grep_text=self.RPC_SERVER_STREAM_RESPONSE,
            assert_msg=self.ERROR_MESSAGE_FOO_RPC_STREAMING_GREP,
        )

        # Verify Client Streaming on Client Device (in this specific test)
        self.assert_logcat(
            sdv_device=self.bar_adb_devices,
            grep_text=self.RPC_CLIENT_STREAM_RESPONSE,
            assert_msg=self.ERROR_MESSAGE_FOO_RPC_STREAMING_GREP,
        )

        # Verify sequence
        self.verify_logs_sequence(
            self.bar_adb_devices,
            self.RPC_SERVER_STREAM_RESPONSE,
            lambda msg: int(re.search(r'Response: ([0-9]+)', msg).group(1)),
        )
        self.verify_logs_sequence(
            self.bar_adb_devices,
            self.RPC_CLIENT_STREAM_RESPONSE,
            lambda msg: int(re.search(r'Response: ([0-9]+)', msg).group(1)),
        )

    ##################################################
    ## Setup/teardown for the test suite and tests. ##
    ##################################################

    def setup_class(self):
        super().setup_class()
        # Get "proxy VM" device which is used for validating the "VM under test" behavior.
        self.bar_adb_devices = self.get_device('device1').adb()

    #############################################################################
    ## Test Pub/Sub.                                                           ##
    ## Test explicitly verifies Bar service bundle subscription on "proxy VM". ##
    ##                                                                         ##
    ## Such behavior implicitly verifies that on the "VM under test":          ##
    ## * Foo service bundle was started by orchestrator configuration,         ##
    ## * Foo service bundle correctly implemented the Service Bundle API,      ##
    ## * Foo metadata was correctly propagated from Service Bundle Registry to ##
    ##    * SDV Lifecycle Agent.                                               ##
    ##    * SDV Orchestrator Agent.                                            ##
    ##    * SDV Authz.                                                         ##
    ## * Foo service bundle registered the Foo topic in SDV Service Discovery, ##
    ## * Foo topic has a valid authz configuration,                            ##
    ## * Cross-vm ACLs were shared.                                            ##
    ## * Foo message was successfully published.                               ##
    #############################################################################

    def test_pub_sub_foo_message(self):
        self.log_enter()
        # FooMessage received by ServiceBundleBar
        self.assert_logcat(
            sdv_device=self.bar_adb_devices,
            grep_text=self.RECEIVED_MESSAGE,
            assert_msg=self.ERROR_MESSAGE_FOO_MESSAGE_GREP,
        )
        self.log_exit()

    #############################################################################
    ## Test RPC.                                                               ##
    ## Test explicitly verifies Bar service bundle RPC calls on "proxy VM".    ##
    ##                                                                         ##
    ## Such behavior implicitly verifies that on the "VM under test":          ##
    ## * Foo service bundle was started by orchestrator configuration,         ##
    ## * Foo service bundle correctly implemented the Service Bundle API,      ##
    ## * Foo metadata was correctly propagated from Service Bundle Registry to ##
    ##    * SDV Lifecycle Agent.                                               ##
    ##    * SDV Orchestrator Agent.                                            ##
    ##    * SDV Authz.                                                         ##
    ## * FooRPC was registered in SDV Service Discovery.                       ##
    ## * FooRPC has a valid authz configuration.                               ##
    ## * Cross-vm ACLs were shared.                                            ##
    ## * Unary and streaming RPC calls were successfully completed.            ##
    #############################################################################

    def test_rpc_foo(self):
        self.log_enter()
        # FooRPC::foo(GetFooRequest) and GetFooResponse are received.
        self.assert_logcat(
            sdv_device=self.bar_adb_devices,
            grep_text=self.RPC_REQUEST_RESPONSE,
            assert_msg=self.ERROR_MESSAGE_FOO_RPC_GREP,
        )
        self.log_exit()

    def test_rpc_streaming(self):
        self.log_enter()
        # FooRPC::fooClientStream and fooServerStream are verified.
        self.verify_logs_streaming_rpc()
        self.log_exit()


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework ( STF )
    sdv_test_runner.run()
