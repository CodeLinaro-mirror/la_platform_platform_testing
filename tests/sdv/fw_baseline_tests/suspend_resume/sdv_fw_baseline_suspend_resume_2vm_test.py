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

"""Two VMs Baseline test for verifying the suspend/resume testing flow.

This test ensures the reliability and stability of the suspend/resume testing
infrastructure for Two VMs.
"""

from absl.testing import parameterized
import sdv_fw_baseline_suspend_resume_test_verification as test_verification
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvFwBaselineSuspendResumeTwoVmTest(
    sdv_base_test.SdvBaseTestClass,
    parameterized.TestCase,
    test_verification.SdvFwBaselineSuspendResumeTestVerification,
):

    def setup_class(self):
        super().setup_class()
        self.sdv_device1 = self.get_device("device1")
        self.sdv_device2 = self.get_device("device2")

        # Prepare Power Management functionality.
        self.sdv_device1.pwm.setup()
        self.sdv_device2.pwm.setup()

    @parameterized.named_parameters(
        {
            "testcase_name": "",
            "idle_seconds": 0,
        },
        {
            "testcase_name": "idle_15_secs",
            "idle_seconds": 15,
        },
    )
    def test_suspend_resume(self, idle_seconds):
        self.sdv_device1.pwm.suspend_resume_ram(suspension_time=idle_seconds)
        self.sdv_device2.pwm.suspend_resume_ram(suspension_time=idle_seconds)

    def test_suspend_prepare_and_cancel(self):
        self.verify_suspend_prepare_and_cancel(self.sdv_device1)
        self.verify_suspend_prepare_and_cancel(self.sdv_device2)


if __name__ == "__main__":
    sdv_test_runner.run()
