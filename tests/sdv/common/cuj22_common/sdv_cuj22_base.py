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

import re
import time
from sdv_test_fw.verification import polling
from vpm.sdv_vpm import SdvVpm


# This base class should be started with two VMs.
# Any test that uses this class must have two VMs and must have the correct orchestration configuration.
# Refer to sample_tests/cujs/cuj-core-22/README.md
class SdvCuj22Base:
    ERROR_MESSAGE_AUTHZ_PUBLISHER_GREP = (
        '\n[FAILURE]: Service Bundle expected to be authorized to publish'
        ' messages'
    )
    ERROR_MESSAGE_AUTHZ_RPC_CLIENT_GREP = (
        '\n[FAILURE]: Service Bundle expected to be authorized to call RPC'
        ' server'
    )

    DEFAULT_REQUIRES_BOOT_LOGS = False

    def setup_cuj22_devices(self, boot_logs=DEFAULT_REQUIRES_BOOT_LOGS):
        """Setup Service and Client devices

        Args:

        boot_logs: If boot logs are required in the test. Reboots the device. If
          this flag is not enabled, it cannot verify by default the service
          started as expected.
        """
        self.setup_server(boot_logs)
        self.setup_client(boot_logs)

    def setup_server(self, boot_logs=DEFAULT_REQUIRES_BOOT_LOGS):
        self.adb_device_server = self.get_device('device1').adb()
        self.server_instance_name = self.adb_device_server.getprop(
            'ro.boot.sdv.instance_name'
        )
        if boot_logs:
            # Accessing boot logs require rebooting the device (b/381241303)
            self.adb_device_server.reboot_device_and_verify_logcat()
            self.verify_server_bundle_started()
        self.server_vpm = SdvVpm(self.adb_device_server)

    def setup_client(self, boot_logs=DEFAULT_REQUIRES_BOOT_LOGS):
        self.adb_device_client = self.get_device('device2').adb()
        self.client_instance_name = self.adb_device_client.getprop(
            'ro.boot.sdv.instance_name'
        )
        if boot_logs:
            # Accessing boot logs require rebooting the device (b/381241303)
            self.adb_device_client.reboot_device_and_verify_logcat()
            self.verify_client_bundle_started()
        self.client_vpm = SdvVpm(self.adb_device_client)

    def verify_server_bundle_started(self):
        self.verify_service_bundle_started(
            self.adb_device_server,
            self.server_instance_name,
            'com.android.sdv.sample.foo',
            'ServiceBundleFoo',
        )

    def verify_client_bundle_started(self):
        self.verify_service_bundle_started(
            self.adb_device_client,
            self.client_instance_name,
            'com.android.sdv.sample.bar',
            'ServiceBundleBar',
        )

    def verify_service_bundle_started(
        self, device, vm_instance, package_name, bundle_name
    ):
        """Verify logs for orchestration configurations.

        Might only be available after adb reboot because debug logs might not be
        setup yet.

        Args:
            device_name: Either self.adb_device_server or self.adb_device_client
            vm_instance: Typically either 'instance1' or 'instance2'
            package_name: Typically either 'com.android.sdv.sample.foo' or
              'com.android.sdv.sample.bar'
            bundle_name: Typically either 'ServiceBundleFoo' or
              'ServiceBundleBar'
        """
        starting_text = (
            'Starting {vm_instance}:{package}.{bundle_name}/instance'
        )
        error_message_creation_grep = (
            '\n[FAILURE]: Service Bundle expected to be started.'
        )

        polling.wait_and_verify_expected_logs(
            sdv_device=device,
            grep_text=starting_text.format(
                vm_instance=vm_instance,
                package=package_name,
                bundle_name=bundle_name,
            ),
            assert_msg=error_message_creation_grep,
        )

    def verify_logs_pub_sub_foo_message(self):
        """Verify logs for Pub/Sub"""

        sent_message = 'Sent.*FooMessage.*42'
        received_message = 'Received.*FooMessage.*42'
        error_message_foo_message_grep = (
            '\n[FAILURE]: Service Bundle expected to send/receive Foo Message.'
        )

        # FooMessage sent by ServiceBundleFoo
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_server,
            grep_text=sent_message,
            assert_msg=error_message_foo_message_grep,
        )
        # FooMessage received by ServiceBundleBar
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_client,
            grep_text=received_message,
            assert_msg=error_message_foo_message_grep,
        )

    def verify_logs_rpc_foo_in_client(self):
        """Verify logs for RPC"""
        rpc_request_response = (
            'Request.*GetFooRequest.*2024.*Response.*GetFooResponse.*2024'
        )
        error_message_foo_rpc_grep = (
            '\n[FAILURE]: Service Bundle expected to call Foo RPC.'
        )

        # FooRPC::foo(GetFooRequest) and GetFooResponse are received.
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_client,
            grep_text=rpc_request_response,
            assert_msg=error_message_foo_rpc_grep,
        )

    def verify_logs_authz_message_publisher(self):
        """Verify logs that Pub is authorized"""
        authz_pubsub_unit_type_log = (
            f'{self.server_instance_name}:com.android.sdv.sample.foo.ServiceBundleFoo/instance'
            ' declares permission to access'
            ' com.android.sdv.sample.foo.FooMessage'
        )

        # Publisher is authorized to publish message.
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_server,
            grep_text=authz_pubsub_unit_type_log,
            assert_msg=self.ERROR_MESSAGE_AUTHZ_PUBLISHER_GREP,
        )

    def verify_logs_authz_message_subscriber(self):
        """Verify logs that Sub is authorized"""
        authz_pubsub_service_unit_log = (
            f'{self.client_instance_name}:com.android.sdv.sample.bar.ServiceBundleBar/instance'
            ' declares permission to access'
            f' {self.server_instance_name}:com.android.sdv.sample.foo.ServiceBundleFoo/instance#main'
        )

        # Subscriber is authorized to discover and to subscribe
        # to the publisher.
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_client,
            grep_text=authz_pubsub_service_unit_log,
            assert_msg=self.ERROR_MESSAGE_AUTHZ_PUBLISHER_GREP,
        )

    def verify_logs_authz_rpc_server(self):
        """Verify logs that RPC server is authorized"""
        authz_rpc_server_log = (
            f'{self.server_instance_name}:com.android.sdv.sample.foo.ServiceBundleFoo/instance'
            ' declares permission to access com.android.sdv.sample.foo.FooRPC,'
            " audit message: Permitted by 'server' permission on service"
            " 'com.android.sdv.sample.foo.FooRPC'"
        )
        error_message_authz_rpc_server_grep = (
            '\n[FAILURE]: Service Bundle expected to be authorized to implement'
            ' RPC interface'
        )

        # RPC server is authorized to implement RPC interface.
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_server,
            grep_text=authz_rpc_server_log,
            assert_msg=error_message_authz_rpc_server_grep,
        )

    def verify_logs_authz_rpc_client(self):
        """Verify logs that RPC client is authorized"""
        authz_rpc_client_log = (
            f'{self.client_instance_name}:com.android.sdv.sample.bar.ServiceBundleBar/instance'
            ' declares permission to access'
            ' instance1:com.android.sdv.sample.foo.ServiceBundleFoo/instance#main,'
            " audit message: Permitted by 'client' permission on service"
            " 'com.android.sdv.sample.foo.FooRPC' with channel 'main'"
        )

        # RPC client is authorized to discover the RPC server.
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_client,
            grep_text=authz_rpc_client_log,
            assert_msg=self.ERROR_MESSAGE_AUTHZ_RPC_CLIENT_GREP,
        )

    def verify_increasing_occurrences_of_pub_sub_foo_message(
        self, n_occurrences=3, timeout=60
    ):
        self._wait_for_new_log_entry(
            self.adb_device_server,
            'Sent.*FooMessage.*42',
            n_occurrences=n_occurrences,
            timeout=timeout,
        )

        self._wait_for_new_log_entry(
            self.adb_device_client,
            'Received.*FooMessage.*42',
            n_occurrences=n_occurrences,
            timeout=timeout,
        )

    def verify_increasing_occurrences_of_rpc_foo_in_client(
        self, n_occurrences=3, timeout=60
    ):
        self._wait_for_new_log_entry(
            self.adb_device_client,
            'Request.*GetFooRequest.*2024.*Response.*GetFooResponse.*2024',
            n_occurrences=n_occurrences,
            timeout=timeout,
        )

    def _wait_for_new_log_entry(
        self, device_adb, grep_text, n_occurrences=3, timeout=60
    ):
        """Waits for a new log entry matching grep_text to appear n_occurrences times.

        It first gets the current timestamp from the device, then polls logcat
        until n_occurrences matching log entries with a later timestamp are
        found.

        Args:
            device_adb: The SdvAdb object for the device.
            grep_text: The text/regex to search for in logcat.
            n_occurrences: The number of new log entries to wait for.
            timeout: The maximum time to wait in seconds.
        """
        initial_timestamp = device_adb.get_current_device_timestamp()

        def _check_for_new_log(device_adb, grep_text, timestamp, n_occurrences):
            logcat_processor = device_adb.advance_logcat()
            log_message = logcat_processor.nth_message(
                n_occurrences, grep_text, timestamp=timestamp, regex=True
            )
            return log_message is not None

        polling.wait_for_true(
            _check_for_new_log,
            device_adb,
            grep_text,
            initial_timestamp,
            n_occurrences,
            timeout=timeout,
        )

    def verify_logs_sequence(
        self, device_adb, grep_text, extract_fn, wait_time_sec=0
    ):
        """Verifies that the sequence of messages in logs is strictly increasing by 1.

        Args:
            device_adb: The SdvAdb object for the device.
            grep_text: The text/regex to search for in logcat.
            extract_fn: A function to extract the sequence number from the log
              line.
            wait_time_sec: How long to wait for the sequence to generate.
        """
        initial_timestamp = device_adb.get_current_device_timestamp()
        if wait_time_sec > 0:
            time.sleep(wait_time_sec)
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

    def verify_comm_stack_authz_logs(self):
        """Verifies all authorization logs for the communication stack.

        This method checks for specific log messages to confirm that publisher,
        subscriber, RPC server, and RPC client are all properly authorized.

        Note: These authorization logs are debug logs and may only be visible
        after an `adb reboot`.
        """
        self.verify_logs_authz_message_publisher()
        self.verify_logs_authz_message_subscriber()
        self.verify_logs_authz_rpc_server()
        self.verify_logs_authz_rpc_client()

    def check_all_comm_stack_logs(self, n_occurrences=3, timeout=60):
        self.verify_logs_pub_sub_foo_message()
        self.verify_logs_rpc_foo_in_client()
        self.verify_increasing_occurrences_of_pub_sub_foo_message(
            n_occurrences=n_occurrences, timeout=timeout
        )
        self.verify_increasing_occurrences_of_rpc_foo_in_client(
            n_occurrences=n_occurrences, timeout=timeout
        )
        self.verify_logs_streaming_rpc_in_client()

    def verify_logs_streaming_rpc_in_client(self):
        """Verify logs for Streaming RPC"""
        ss_log = 'fooServerStream Response: [0-9][0-9]*'
        cs_log = 'Request: fooClientStream request: [0-9][0-9]*'

        # Verify Server Streaming on Client Device
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_client,
            grep_text=ss_log,
            assert_msg=(
                '\n[FAILURE]: Service Bundle expected to call Server Streaming'
                f' RPC: {ss_log}'
            ),
        )

        # Verify Client Streaming on Server Device
        polling.wait_and_verify_expected_logs(
            sdv_device=self.adb_device_server,
            grep_text=cs_log,
            assert_msg=(
                '\n[FAILURE]: Service Bundle expected to call Client Streaming'
                f' RPC: {cs_log}'
            ),
        )

        # Verify sequence
        # We wait 1s for server streaming because it sends responses rapidly (every 10ms),
        # which is enough to generate a good sequence of logs.
        self.verify_logs_sequence(
            self.adb_device_client,
            ss_log,
            lambda msg: int(re.search(r'Response: ([0-9]+)', msg).group(1)),
            wait_time_sec=1,
        )
        # We wait 5s for client streaming because the client sends a stream of 5 messages
        # (taking ~40ms) and then sleeps for 1s. Waiting 5s ensures we capture multiple
        # streams to verify the sequence across stream boundaries.
        self.verify_logs_sequence(
            self.adb_device_server,
            cs_log,
            lambda msg: int(re.search(r'request: ([0-9]+)', msg).group(1)),
            wait_time_sec=5,
        )
