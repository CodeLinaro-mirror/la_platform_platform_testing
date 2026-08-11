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

"""Verification logic for suspend/resume baseline tests.

This class encapsulates the verification steps used across both single and
multi-VM test scenarios. It is intended to be used exclusively by the
`sdv_fw_baseline_suspend_resume_*vm_test.py` test suites to ensure consistent
validation behavior.
"""

from mobly import asserts
from sdv_test_fw.pwm import power_management


class SdvFwBaselineSuspendResumeTestVerification:

    def verify_suspend_prepare_and_cancel(self, device):
        """Verifies the cancelation of suspend preparation for a given device."""
        device.pwm.prepare_to_suspend_to_ram()
        asserts.assert_equal(
            device.pwm.status(),
            power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND,
            "Device not prepared for suspend",
        )
        device.pwm.cancel()
        asserts.assert_equal(
            device.pwm.status(),
            power_management.PWMStatus.ACTIVE,
            "Device not ACTIVE after cancel",
        )
        # Ensure the VM itself is still running at the host level
        asserts.assert_true(
            device.vm.is_running(),
            "VM is not in RUNNING state after suspend cancelation.",
        )
