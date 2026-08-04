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

"""One VM Baseline test for verifying the Device Host Interaction interface.

This test ensures the DHI interface works as intended across all supported
environments. DHI is a specialized framework interface that adapts its execution
based on the test environment, providing a completely transparent experience
to the user.
"""

from mobly import asserts
from sdv_fw_baseline_dhi_common import SdvFwBaselineDHICommon
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvFWBaselineDHIOneVMTest(
    sdv_base_test.SdvBaseTestClass, SdvFwBaselineDHICommon
):

    def setup_class(self):
        super().setup_class()

        self.sdv_device = self.get_device("device1")
        self.sdv_device.vm.prepare()

    def test_verify_remote_cf_instantiation(self):
        asserts.skip_if(
            not self.is_cf_remote(self.sdv_device),
            "This test is relevant only for remote CF execution.",
        )
        self.verify_remote_cf_instantiation(self.sdv_device)

    def test_verify_local_cf_instantiation(self):
        asserts.skip_if(
            not self.is_cf_local(self.sdv_device),
            "This test is relevant only for local CF execution.",
        )
        self.verify_local_cf_instantiation(self.sdv_device)

    def test_verify_hw_instantiation(self):
        asserts.skip_if(
            not self.is_hw(self.sdv_device),
            "This test is relevant only for HW execution.",
        )
        self.verify_hw_instantiation(self.sdv_device)

    def test_stop_start_vm(self):
        """Test that we can start and stop a VM."""
        # TODO(b/505325179): Remove skip once supported on HW.
        asserts.skip_if(
            self.is_hw(self.sdv_device),
            "Stop/Start is not supported on HW.",
        )
        self.verify_stop_start_vm(self.sdv_device)

    def test_restart_vm(self):
        """Test that we can restart a VM."""
        # TODO(b/505325179): Remove skip once supported on HW.
        asserts.skip_if(
            self.is_hw(self.sdv_device),
            "Restart is not supported on HW.",
        )
        self.verify_restart_vm(self.sdv_device)

    def test_powerbtn_vm(self):
        """Test powerbtn event in the VM."""
        self.verify_powerbtn_vm(self.sdv_device)

    def test_status_vm(self):
        """Test status query of the VM."""
        self.verify_status_vm(self.sdv_device)


if __name__ == "__main__":
    sdv_test_runner.run()
