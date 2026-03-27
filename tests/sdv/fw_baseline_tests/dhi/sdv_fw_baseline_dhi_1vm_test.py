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
from mobly.controllers.android_device_lib import adb
from sdv_test_fw.device.dhi import device_host_interaction
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvFWBaselineDHIOneVMTest(sdv_base_test.SdvBaseTestClass):

    def setup_class(self):
        super().setup_class()

        self.sdv_device = self.get_device("device1")

    def test_verify_remote_instantiation(self):
        asserts.skip_if(
            self.is_local_run(),
            "This test is relevant only for remote execution.",
        )

        asserts.assert_equal(
            self.sdv_device.vm.implementation_info, "remote CF VM"
        )

    def test_verify_local_cf_instantiation(self):
        asserts.skip_if(
            not self.is_local_run(),
            "This test is relevant only for local execution.",
        )
        asserts.skip_if(
            self.sdv_device.info.is_hardware,
            "This test is relevant only for local CF execution.",
        )

        asserts.assert_equal(
            self.sdv_device.vm.implementation_info, "local CF VM"
        )

    def test_stop_start_vm(self):
        """Test that we can start and stop a VM."""
        try:
            self.sdv_device.vm.stop()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to stop VM: {e}")

        try:
            self.sdv_device.vm.start()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to start VM: {e}")

    def test_restart_vm(self):
        """Test that we can restart a VM."""
        try:
            self.sdv_device.vm.restart()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to restart VM: {e}")

    def test_powerwash_vm(self):
        """Test that we can powerwash a VM."""
        try:
            self.sdv_device.vm.powerwash()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to powerwash VM: {e}")

    def test_powerbtn_vm(self):
        """Test powerbtn event in the VM."""
        try:
            self.sdv_device.vm.powerbtn()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to trigger powerbtn in VM: {e}")


if __name__ == "__main__":
    sdv_test_runner.run()
