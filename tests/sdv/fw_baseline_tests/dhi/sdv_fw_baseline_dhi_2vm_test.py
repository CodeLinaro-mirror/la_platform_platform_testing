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

"""Two VMs Baseline test for verifying the Device Host Interaction interface.

This test ensures the DHI interface works as intended across all supported
environments. DHI is a specialized framework interface that adapts its execution
based on the test environment, providing a completely transparent experience
to the user.
"""

import logging
from absl.testing import parameterized
from mobly import asserts
from sdv_fw_baseline_dhi_common import SdvFwBaselineDHICommon
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvFWBaselineDHITwoVMTest(
    sdv_base_test.SdvBaseTestClass,
    SdvFwBaselineDHICommon,
    parameterized.TestCase,
):
    _DHI_TEST_PARAMS = (
        {
            "testcase_name": "device1",
            "device_tag": "device1",
        },
        {
            "testcase_name": "device2",
            "device_tag": "device2",
        },
    )

    def setup_class(self):
        super().setup_class()

        self.sdv_device1 = self.get_device("device1")
        self.sdv_device2 = self.get_device("device2")
        self.sdv_device1.vm.prepare()
        self.sdv_device2.vm.prepare()

    def teardown_test(self):
        # Verify both devices are responsive after every test.
        asserts.assert_true(
            self.sdv_device1.adb().is_shell_reachable(),
            msg=(
                "Device1 is not reachable by ADB after the test when it should."
            ),
        )
        asserts.assert_true(
            self.sdv_device2.adb().is_shell_reachable(),
            msg=(
                "Device2 is not reachable by ADB after the test when it should."
            ),
        )

    @parameterized.named_parameters(*_DHI_TEST_PARAMS)
    def test_verify_remote_cf_instantiation(self, device_tag):
        device = self.get_device(device_tag)
        asserts.skip_if(
            not self.is_cf_remote(device),
            "This test is relevant only for remote CF execution.",
        )
        self.verify_remote_cf_instantiation(device)

    @parameterized.named_parameters(*_DHI_TEST_PARAMS)
    def test_verify_local_cf_instantiation(self, device_tag):
        device = self.get_device(device_tag)
        asserts.skip_if(
            not self.is_cf_local(device),
            "This test is relevant only for local CF execution.",
        )
        self.verify_local_cf_instantiation(device)

    @parameterized.named_parameters(*_DHI_TEST_PARAMS)
    def test_verify_hw_instantiation(self, device_tag):
        device = self.get_device(device_tag)
        asserts.skip_if(
            not self.is_hw(device),
            "This test is relevant only for HW execution.",
        )
        self.verify_hw_instantiation(device)

    @parameterized.named_parameters(*_DHI_TEST_PARAMS)
    def test_restart_vm(self, device_tag):
        """Test that we can restart a VM."""
        device = self.get_device(device_tag)
        # TODO(b/505241414): Remove skip once supported.
        asserts.skip_if(
            self.is_cf_remote(device),
            "Restart is not supported for multiVM in HO.",
        )
        # TODO(b/505325179): Remove skip once supported on HW.
        asserts.skip_if(
            self.is_hw(device),
            "Restart is not supported on HW.",
        )
        self.verify_restart_vm(device)

    @parameterized.named_parameters(*_DHI_TEST_PARAMS)
    def test_powerbtn_vm(self, device_tag):
        """Test powerbtn event in the VM."""
        device = self.get_device(device_tag)
        self.verify_powerbtn_vm(device)

    @parameterized.named_parameters(*_DHI_TEST_PARAMS)
    def test_status_vm(self, device_tag):
        """Test status query of the VM."""
        device = self.get_device(device_tag)
        self.verify_status_vm(device)

    @parameterized.named_parameters(
        {
            "testcase_name": "device1",
            "device_tag": "device1",
            "device_tag_outofscope": "device2",
        },
        {
            "testcase_name": "device2",
            "device_tag": "device2",
            "device_tag_outofscope": "device1",
        },
    )
    def test_stop_start(self, device_tag, device_tag_outofscope):
        """Test that we can start and stop a VM.

        Verify only the affected device is offline after stopping.
        """
        device = self.get_device(device_tag)
        # TODO(b/505240108): Remove skip once supported.
        asserts.skip_if(
            self.is_cf_remote(device),
            "Stop/Start is not supported for multiVM in HO.",
        )
        # TODO(b/505325179): Remove skip once supported on HW.
        asserts.skip_if(
            self.is_hw(device),
            "Stop/Start is not supported on HW.",
        )

        self.verify_stop_vm(device)

        # The other device should be online and responsive.
        device_online = self.get_device(device_tag_outofscope)
        asserts.assert_true(
            device_online.adb().is_shell_reachable(),
            msg=(
                "Not affected device is not reachable by ADB; only the DUT"
                " should be offline when stopping the VM."
            ),
        )

        self.verify_start_vm(device)


if __name__ == "__main__":
    sdv_test_runner.run()
