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

import logging
from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.verification import polling


class SdvSampleAuthzTest(sdv_base_test.SdvBaseTestClass):

    GET_AUTHZ_ENABLE_PROP_CMD = "getprop sdv.authz.enable"
    AUTHZ_TEST_DRIVER_LOG_TAG = "authz_test_driver"

    EXPECTED_AUTHZ_DENIAL_LOGS = [
        (
            r"Non-connectable RPC server was not discovered due to permissions"
            r" configuration as it was expected\.|VM-denied RPC server was"
            r" discovered locally, which is expected on single VM\."
        ),
        (
            r"Non-connectable RPC server denied connection due to permissions"
            r" configuration as it was expected\."
        ),
        (
            r"Non-connectable DT publisher was not discovered due to"
            r" permissions configuration as it was expected\.|VM-denied DT"
            r" publisher was discovered locally, which is expected on"
            r" single VM\."
        ),
        (
            r"Non-connectable DT publisher denied connection due to permissions"
            r" configuration as it was expected\."
        )
    ]

    def setup_class(self):
        super().setup_class()
        self.device = self.get_device("device1")
        adb_device = self.device.adb()
        adb_device.wait_for_device_online()
        adb_device.reboot_device()
        adb_device.wait_for_device_online()
        adb_device.verify_logcat_is_running()

    def test_authz_enforcement(self):
        """
        Verifies SDV Authorization ACLs by checking the exact denial logs
        from the AuthzTestDriver.
        """
        self.device.adb().log().info("Checking sdv.authz.enable property...")

        authz_prop = self.device.adb().execute_shell_command(
            self.GET_AUTHZ_ENABLE_PROP_CMD
        ).strip()

        self.device.adb().log().info(f"Property sdv.authz.enable returned: '{authz_prop}'")

        self.device.adb().log().info("Polling for expected AuthzTestDriver denial logs...")

        for expected_log in self.EXPECTED_AUTHZ_DENIAL_LOGS:
            polling.wait_and_verify_expected_logs(
                sdv_device=self.device.adb(),
                grep_text=self.AUTHZ_TEST_DRIVER_LOG_TAG,
                expected_result=expected_log,
                assert_msg=f"AuthzTestDriver failed to log expected denial: {expected_log}",
            )


if __name__ == "__main__":
    sdv_test_runner.run()