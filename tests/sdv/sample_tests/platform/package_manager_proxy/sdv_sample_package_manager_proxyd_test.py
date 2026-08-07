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

"""SDV sample 'Package Manager Proxy' test.

Verifies:
* The packagemanagerproxyd_testclient successfully fetches
  package information for the target package without errors.
"""

import logging
import re
from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvSamplePackageManagerProxydTest(sdv_base_test.SdvBaseTestClass):

    TARGET_PACKAGE_NAME = "com.android.car.carlauncher"
    TEST_CLIENT_CMD_FORMAT = (
        "/vendor/bin/packagemanagerproxyd_testclient {package_name}"
    )

    EXPECTED_OUTPUT_REGEX_FORMAT = (
        r'^Fetching package info for "{package_name}"\n'
        r"Uid: \d+\n"
        r"Version Code: \d+\n"
        r"Fetched package name from Uid: {package_name}$"
    )

    KNOWN_CPP_CLIENT_ERRORS = [
        "Usage: proxymanagerproxyd_testclient",
        "getPackageUid failed:",
        "getVersionCodeForPackage failed:",
        "getNamesForUids failed:",
        "Expected 1 returned package name, actually received",
        "Package names do not match.",
    ]

    ERROR_MSG_CMD_EXECUTION_FAILED = (
        "Failed to execute packagemanagerproxyd test client."
    )
    ERROR_MSG_KNOWN_CLIENT_ERROR = (
        "Test failed: Client threw a known error: '{error_msg}'"
    )
    ERROR_MSG_OUTPUT_FORMAT_MISMATCH = (
        "Test failed: Output did not match the expected successful format."
    )

    def setup_class(self):
        super().setup_class()
        self.ivi_vm = self.get_device("device1").adb()
        self.ivi_vm.wait_for_device_online()

    def test_fetch_package_info(self):
        # 1. Format and execute the command
        cmd = self.TEST_CLIENT_CMD_FORMAT.format(
            package_name=self.TARGET_PACKAGE_NAME
        )
        logging.info(f"Executing command: {cmd}")

        try:
            output = self.ivi_vm.execute_shell_command(cmd)
        except Exception as e:
            asserts.fail(
                self.ERROR_MSG_CMD_EXECUTION_FAILED, extras={"error": str(e)}
            )

        output_str = str(output).strip()

        # 2. Check for known error strings
        for error_msg in self.KNOWN_CPP_CLIENT_ERRORS:
            asserts.assert_false(
                error_msg in output_str,
                self.ERROR_MSG_KNOWN_CLIENT_ERROR.format(error_msg=error_msg),
                extras={"actual_output": output_str},
            )

        # 3. Format expected regex and assert match
        # Parse stdout directly. wait_and_verify_expected_logs() fails because this binary doesn't write success data to Logcat.
        expected_pattern = self.EXPECTED_OUTPUT_REGEX_FORMAT.format(
            package_name=self.TARGET_PACKAGE_NAME
        )
        match = re.search(expected_pattern, output_str, re.MULTILINE)

        asserts.assert_is_not_none(
            match,
            self.ERROR_MSG_OUTPUT_FORMAT_MISMATCH,
            extras={
                "actual_output": output_str,
                "expected_pattern": expected_pattern,
            },
        )

    def teardown_test(self):
        logging.info("Custom Package Manager Proxy test class teardown")
        self.clear_all_devices()
        super().teardown_test()


if __name__ == "__main__":
    sdv_test_runner.run()
