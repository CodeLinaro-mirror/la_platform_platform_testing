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

"""SDV Lifecycle Rlimit Enforcement E2E Test"""

import logging
from mobly import asserts
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner
from sdv_test_fw.verification import polling


class SdvE2EServiceBundleRlimitsSchedulingTest(sdv_base_test.SdvBaseTestClass):

    # Path to the sample's orchestration config on the device.
    SAMPLE_ORCH_CONFIG_PATH = "/apex/com.android.sdv.sample.lifecycle/etc/orchestration/rlimit_enforcement.config"
    # Expected test presets config path.
    EXPECTED_PRESETS_PATH = (
        "/system/etc/scheduling/lifecycle_test_presets.textproto"
    )

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")
        self.adb = self.sdv_device.adb()

    def test_rlimit_enforcement(self):
        """Verifies that CAP_SYS_NICE overrides rlimits and unprivileged bundles can dynamically adjust priorities."""

        self.log_test_info("Starting Rlimit Enforcement Sample Test")

        # 1. Check that the boot property is properly set to test presets.
        # This verification is done at the earliest point in the test; if unset, fail the test immediately.
        boot_prop = self.adb.prop.get(
            SdvDeviceProperty.LIFECYCLE_CONFIG_PATH_BOOT
        )

        logging.info(f"Checking properties: boot_prop='{boot_prop}'")

        asserts.assert_true(
            boot_prop,
            "Boot property"
            f" '{SdvDeviceProperty.LIFECYCLE_CONFIG_PATH_BOOT.value}' is"
            f" not set to test presets ({self.EXPECTED_PRESETS_PATH}). The"
            " VM must be booted with extra kernel command line parameters"
            " or system properties configuring the test presets before"
            " running this test.",
        )

        # 2. Set orchestrator config path to launch our test service bundles.
        logging.info(
            "Setting orchestrator config path to"
            f" {self.SAMPLE_ORCH_CONFIG_PATH}"
        )
        self.adb.prop.set(
            SdvDeviceProperty.ORCHESTRATOR_CONFIG_PATH,
            self.SAMPLE_ORCH_CONFIG_PATH,
        )

        # 3. Reboot device to apply orchestration config and start services.
        logging.info("Rebooting device to start test bundles...")
        self.adb.reboot_device()
        self.adb.wait_for_boot_complete()

        # 4. Verify logcat for both privileged and unprivileged service bundles.
        logging.info("Waiting for RlimitPrivilegedBundle verification log...")
        privileged_regex = (
            r"RlimitPrivilegedBundle: successfully applied RT priority 50 and"
            r" nice -15 despite rlimits \(CAP_SYS_NICE override verified\)\."
        )
        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="RlimitPrivilegedBundle:",
            expected_result=privileged_regex,
            timeout=120,
            assert_msg=(
                "Could not find RlimitPrivilegedBundle CAP_SYS_NICE override"
                " verification log in logcat."
            ),
        )

        logging.info(
            "Waiting for RlimitPrivilegedBundle reset_on_fork verification"
            " log..."
        )
        reset_on_fork_regex = (
            r"RlimitPrivilegedBundle: verified reset_on_fork reset thread"
            r" priority"
            r" \(policy=SCHED_OTHER, nice=0\)\."
        )
        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="RlimitPrivilegedBundle:",
            expected_result=reset_on_fork_regex,
            timeout=120,
            assert_msg=(
                "Could not find RlimitPrivilegedBundle reset_on_fork"
                " verification log in logcat."
            ),
        )

        logging.info("Waiting for RlimitUnprivilegedBundle verification log...")
        unprivileged_regex = (
            r"RlimitUnprivilegedBundle: successfully dynamically adjusted"
            r" priorities within rlimits as expected \(two-way adjustment"
            r" verified\)\."
        )
        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="RlimitUnprivilegedBundle:",
            expected_result=unprivileged_regex,
            timeout=120,
            assert_msg=(
                "Could not find RlimitUnprivilegedBundle two-way adjustment"
                " verification log in logcat."
            ),
        )

        self.log_test_info(
            "Rlimit Enforcement Sample Test completed successfully"
        )


if __name__ == "__main__":
    sdv_test_runner.run()
