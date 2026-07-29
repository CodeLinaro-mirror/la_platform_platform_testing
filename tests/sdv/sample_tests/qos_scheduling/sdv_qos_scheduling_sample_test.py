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

"""SDV QoS Scheduling Sample E2E Test"""

import logging
import re
from mobly import asserts
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner
from sdv_test_fw.verification import polling


class SdvQosSchedulingSampleTest(sdv_base_test.SdvBaseTestClass):

    # Path to the sample's orchestration config on the device.
    SAMPLE_ORCH_CONFIG_PATH = (
        "/etc/orch/vm_qos_scheduling_orch_config.textproto"
    )

    # Threshold for speedup (Elevated vs Normal).
    MIN_SPEEDUP_THRESHOLD = 1.5

    # Expected test presets config path.
    EXPECTED_PRESETS_PATH = (
        "/system/etc/scheduling/lifecycle_test_presets.textproto"
    )

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device("device1")
        self.adb = self.sdv_device.adb()

        # Ensure the device is rooted for setprop and reboot.
        self.adb.root_device()

        # Backup the current orchestrator config path.
        self.original_orch_config = self.adb.prop.get(
            SdvDeviceProperty.ORCHESTRATOR_CONFIG_PATH
        )
        logging.info(
            f"Original orchestrator config: {self.original_orch_config}"
        )

    def teardown_class(self):
        # If setup_class failed before self.adb was assigned, skip restoring.
        if not hasattr(self, "adb"):
            super().teardown_class()
            return

        # Ensure the device is rooted before restoring.
        self.adb.root_device()

        # Restore the original orchestrator config path and reboot to return to baseline.
        logging.info(
            f"Restoring orchestrator config to: {self.original_orch_config}"
        )
        self.adb.prop.set(
            SdvDeviceProperty.ORCHESTRATOR_CONFIG_PATH,
            self.original_orch_config,
        )
        self.adb.reboot_device()
        super().teardown_class()

    def test_qos_scheduling_performance(self):
        """Verifies that the elevated scheduling profile performs better than the normal profile."""

        self.log_test_info("Starting QoS Scheduling Performance Test")

        # Verify that the VM was booted with the test presets configuration.
        boot_prop = self.adb.prop.get(
            SdvDeviceProperty.LIFECYCLE_CONFIG_PATH_BOOT
        )
        asserts.assert_true(
            boot_prop,
            "Boot property"
            f" '{SdvDeviceProperty.LIFECYCLE_CONFIG_PATH_BOOT.value}' is"
            f" not set to test presets ({self.EXPECTED_PRESETS_PATH}). The"
            " VM must be booted with extra kernel command line parameters"
            " configuring the test presets before running this test.",
        )

        # 1. Set the orchestrator configuration path.

        logging.info(
            "Setting orchestrator config path to"
            f" {self.SAMPLE_ORCH_CONFIG_PATH}"
        )
        self.adb.prop.set(
            SdvDeviceProperty.ORCHESTRATOR_CONFIG_PATH,
            self.SAMPLE_ORCH_CONFIG_PATH,
        )

        # 2. Reboot the device to apply changes and start services.
        logging.info("Rebooting device to apply orchestration config...")
        self.adb.reboot_device()
        self.adb.wait_for_boot_complete()

        # 3. Observe the logs for performance comparison.
        # Example log: Normal: 11.5M, Elevated: 101.1M (Elevated is 8.80x faster)
        logging.info("Waiting for performance test results in logs...")

        # We wait for the specific comparison log line for Elevated.
        elevated_regex = (
            r"Normal: .*, Elevated: .* \(Elevated is ([\d.]+)x faster\)"
        )
        # We wait for the specific comparison log line for Realtime.
        realtime_regex = (
            r"Normal: .*, Realtime: .* \(Realtime is ([\d.]+)x faster\)"
        )

        # Use polling to wait for the logs.
        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="Normal:",
            expected_result=elevated_regex,
            timeout=120,  # The test runs for 10s, but boot + service startup takes time.
            assert_msg=(
                "Could not find Elevated performance comparison log in logcat."
            ),
        )

        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="Realtime is",
            expected_result=realtime_regex,
            timeout=120,
            assert_msg=(
                "Could not find Realtime performance comparison log in logcat."
            ),
        )

        # 4. Extract and validate the speedup ratios.
        logcat_processor = self.adb.advance_logcat()

        # Check Elevated speedup
        speedup_e = self._get_speedup_coefficient(
            logcat_processor, elevated_regex, "Elevated"
        )
        asserts.assert_greater_equal(
            speedup_e,
            self.MIN_SPEEDUP_THRESHOLD,
            f"Elevated speedup ratio {speedup_e}x is below the expected"
            f" threshold of {self.MIN_SPEEDUP_THRESHOLD}x.",
        )

        # Check Realtime speedup
        speedup_r = self._get_speedup_coefficient(
            logcat_processor, realtime_regex, "Realtime"
        )
        asserts.assert_greater_equal(
            speedup_r,
            self.MIN_SPEEDUP_THRESHOLD,
            f"Realtime speedup ratio {speedup_r}x is below the expected"
            f" threshold of {self.MIN_SPEEDUP_THRESHOLD}x.",
        )

        # 5. Verify PolicyOffender enforcement under IDLE preset.
        logging.info(
            "Waiting for PolicyOffender enforcement verification log..."
        )
        offender_error_regex = (
            r"PolicyOffender failed to set elevated scheduling policy as"
            r" expected: Operation not permitted \(os error 1\)"
        )
        client_confirmation_regex = (
            r"PolicyOffender successfully failed to set elevated scheduling"
            r" policy"
        )

        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="PolicyOffender failed to set elevated",
            expected_result=offender_error_regex,
            timeout=120,
            assert_msg=(
                "Could not find PolicyOffender OS error log (Operation not"
                " permitted) in logcat."
            ),
        )

        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="PolicyOffender successfully failed",
            expected_result=client_confirmation_regex,
            timeout=120,
            assert_msg=(
                "Could not find PolicyOffender client confirmation log in"
                " logcat."
            ),
        )

        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="PolicyOffender verified rlimit enforcement",
            expected_result=(
                r"PolicyOffender verified rlimit enforcement: failed to set"
                r" nice -5 under preset as expected"
            ),
            timeout=120,
            assert_msg=(
                "Could not find PolicyOffender rlimit enforcement verification"
                " log in logcat."
            ),
        )

        # 6. Verify privilege override on CUSTOM preset and reset on fork behavior.
        logging.info("Waiting for privilege override verification log...")
        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="PerformanceTesterRealtime verified privilege override",
            expected_result=(
                r"PerformanceTesterRealtime verified privilege override:"
                r" successfully applied RT priority under CUSTOM preset as"
                r" expected"
            ),
            timeout=120,
            assert_msg=(
                "Could not find CUSTOM preset privilege override verification"
                " log."
            ),
        )

        polling.wait_and_verify_expected_logs(
            self.adb,
            grep_text="SCHED_FLAG_RESET_ON_FORK verified",
            expected_result=(
                r"SCHED_FLAG_RESET_ON_FORK verified: child process policy"
                r" successfully reset to SCHED_OTHER \(0\)!"
            ),
            timeout=120,
            assert_msg=(
                "Could not find SCHED_FLAG_RESET_ON_FORK verification log in"
                " PerformanceTesterRealtime."
            ),
        )

        self.log_test_info(
            "QoS Scheduling Performance Test completed successfully"
        )

    def _get_speedup_coefficient(self, logcat_processor, regex, label):
        """Extracts the speedup coefficient from the logs using the provided regex."""
        log = logcat_processor.nth_message(1, regex, regex=True)
        match = re.search(regex, log)
        asserts.assert_true(
            match, f"Failed to parse {label} speedup ratio from log: {log}"
        )
        speedup = float(match.group(1))
        logging.info(f"Detected {label} speedup ratio: {speedup}x")
        return speedup


if __name__ == "__main__":
    sdv_test_runner.run()
