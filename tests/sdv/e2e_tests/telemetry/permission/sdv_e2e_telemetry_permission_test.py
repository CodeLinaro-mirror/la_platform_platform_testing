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

"""SDV E2E Telemetry Permission Enforcement Test"""

from android.platform.test.flag import RequiresFlagsDisabled, RequiresFlagsEnabled
from mobly import asserts
from sdv_telemetry_test_execution import telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import shlex_join
from sdv_test_fw.test_execution import sdv_test_runner


class SdvE2ETelemetryPermissionTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    _PACKAGE_WITH_PERM = "com.android.sdv.telemetry.tests.permission.with_perm"
    _PACKAGE_WITHOUT_PERM = (
        "com.android.sdv.telemetry.tests.permission.without_perm"
    )
    _CLIENT_PATH = "/data/local/tmp/sdv_telemetry_permission_test_client"

    _EXIT_CODE_SUCCESS = 0
    _EXIT_CODE_SECURITY_DENIED = 1

    @property
    def android_device(self):
        """Underlying Mobly AndroidDevice for FlagValueProvider / RequiresFlagsEnabled."""
        return self.sdv_device.adb()._SdvAdb__android_device

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")
        self.sdv_device.adb().root_device()

    def _get_app_uid(self, package_name: str) -> str:
        cmd = shlex_join(["pm", "list", "packages", "-U", package_name])
        output = self.sdv_device.adb().execute_shell_command(cmd)

        asserts.assert_in(
            "uid:",
            output,
            f"Could not find UID for package {package_name} in: {output}",
        )
        # output format: 'package:com.android.sdv.telemetry.tests.permission.with_perm uid:10199,1010199'
        # In multi-user setups like Automotive, 'pm list packages -U' returns
        # comma-separated UIDs for each user (e.g. user 0 '10199', user 10 '1010199').
        # We use the first UID (user 0, system user) since the test runs under user 0.
        raw_uid = output.split("uid:")[1].strip()
        return raw_uid.split(",")[0].strip()

    def _run_client(self, package_name: str, expected_exit_code: int) -> None:
        app_uid = self._get_app_uid(package_name)

        self.sdv_device.adb().log().info(
            f"Running client as UID {app_uid} ({package_name})"
        )
        cmd = shlex_join(["su", app_uid, self._CLIENT_PATH])
        output = self.sdv_device.adb().execute_shell_command(
            f"{cmd}; echo $?",
            raise_exception=False,
        )

        self.sdv_device.adb().log().info(f"Client output: {output}")
        lines = output.strip().splitlines()
        asserts.assert_true(lines, f"No output received when running {cmd}")

        exit_code = int(lines[-1].strip())
        asserts.assert_equal(
            exit_code,
            expected_exit_code,
            f"Expected exit code {expected_exit_code}, but got {exit_code}."
            f" Output: {output}",
        )

    @RequiresFlagsEnabled(
        ["com.android.sdv.telemetry.flags.telemetry_permission_enabled"],
        device_name="android_device",
    )
    def test_client_without_permission(self):
        self._run_client(
            self._PACKAGE_WITHOUT_PERM, self._EXIT_CODE_SECURITY_DENIED
        )

    @RequiresFlagsEnabled(
        ["com.android.sdv.telemetry.flags.telemetry_permission_enabled"],
        device_name="android_device",
    )
    def test_client_with_permission(self):
        self._run_client(self._PACKAGE_WITH_PERM, self._EXIT_CODE_SUCCESS)

    @RequiresFlagsDisabled(
        ["com.android.sdv.telemetry.flags.telemetry_permission_enabled"],
        device_name="android_device",
    )
    def test_client_without_permission_flag_disabled(self):
        self._run_client(self._PACKAGE_WITHOUT_PERM, self._EXIT_CODE_SUCCESS)

    @RequiresFlagsDisabled(
        ["com.android.sdv.telemetry.flags.telemetry_permission_enabled"],
        device_name="android_device",
    )
    def test_client_with_permission_flag_disabled(self):
        self._run_client(self._PACKAGE_WITH_PERM, self._EXIT_CODE_SUCCESS)


if __name__ == "__main__":
    sdv_test_runner.run()
