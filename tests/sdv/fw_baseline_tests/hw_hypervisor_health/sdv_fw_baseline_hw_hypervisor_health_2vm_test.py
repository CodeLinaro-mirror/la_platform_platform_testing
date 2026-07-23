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

"""Two VMs Baseline test for verifying the hardware hypervisor health testing flow.

This test ensures the reliability and stability of the hardware diagnostic
infrastructure on hardware for Two VMs.

The test verifies:
  1. Connection to the hypervisor.
  2. Responsiveness of the test environment.
  3. Correct hypervisor setup for PWM operations.
"""

import logging

import sdv_fw_baseline_hw_hypervisor_health_test_verification as test_verification
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvFwBaselineHwHypervisorHealthTwoVmTest(
    sdv_base_test.SdvBaseTestClass,
    test_verification.SdvFwBaselineHwHypervisorHealthTestVerification,
):

    def setup_class(self):
        logging.info("Setup before test.")
        super().setup_class()
        self.sdv_device1 = self.get_device("device1")
        self.sdv_device2 = self.get_device("device2")

        # Prepare Power Management functionality to be able to verify setup.
        self.sdv_device1.pwm.setup()
        self.sdv_device2.pwm.setup()

    def setup_test(self):
        logging.info("Setting up before test case.")
        super().setup_test()

        self.infra_error_if_device_is_not_responsive(self.sdv_device1)
        self.infra_error_if_device_is_not_responsive(self.sdv_device2)

        # Useful for debugging specific errors in the test.
        self.log_vm_info(self.sdv_device1)
        self.log_vm_info(self.sdv_device2)

    def teardown_test(self):
        logging.info("Cleaning up after test case.")

        # Useful for debugging specific errors in the test.
        self.log_vm_info(self.sdv_device1)
        self.log_vm_info(self.sdv_device2)

        super().teardown_test()

    def teardown_class(self):
        logging.info("Cleaning up after test.")
        # Concluding the sleep process makes adb connection to get lost
        # because the device hangs. We cannot clean up the spawned processes
        # in QNX. This is a known limitation of the current approach.
        # See b/487626556 for details.
        logging.debug(
            "Not possible to fully clean spawned daemon for powerbtn in QNX."
            " This is a known limitation"
        )
        super().teardown_class()

    def test_verify_host_connection(self):
        self.verify_host_connection()

    def test_powerbtn_daemon_is_running_in_host(self):
        self.verify_powerbtn_daemon_is_running_in_host(self.sdv_device1)
        self.verify_powerbtn_daemon_is_running_in_host(self.sdv_device2)

    def test_device_is_responsive(self):
        self.verify_device_is_responsive(self.sdv_device1)
        self.verify_device_is_responsive(self.sdv_device2)


if __name__ == "__main__":
    sdv_test_runner.run()
