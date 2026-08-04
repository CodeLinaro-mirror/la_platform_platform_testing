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

"""Base Class for Device Host Interaction (DHI) availability tests."""

import logging

from mobly import asserts
from sdv_test_fw.device import sdv_device
from sdv_test_fw.device import sdv_property
from sdv_test_fw.dhi import device_host_interaction


class SdvFwBaselineDHICommon:
    """Common device-level assertions and logic for DHI tests."""

    def is_cf_local(self, device: sdv_device.SdvDevice) -> bool:
        """Returns True if the test execution is local Cuttlefish."""
        return self.is_local_run() and not device.info.is_hardware

    def is_cf_remote(self, device: sdv_device.SdvDevice) -> bool:
        """Returns True if the test execution is remote Cuttlefish."""
        return not self.is_local_run() and not device.info.is_hardware

    def is_hw(self, device: sdv_device.SdvDevice) -> bool:
        """Returns True if the test execution is hardware."""
        return device.info.is_hardware

    def _verify_instance_name_after_booting(self, device: sdv_device.SdvDevice):
        """Verifies that the instance name after booting matches the original one."""
        instance_name = device.adb().prop.get(
            sdv_property.SdvDeviceProperty.INSTANCE_NAME
        )
        asserts.assert_equal(
            instance_name,
            device.info.instance_name,
            msg="Instance name changed after booting.",
        )

    def verify_remote_cf_instantiation(self, device: sdv_device.SdvDevice):
        asserts.assert_equal(device.vm.implementation_info, "remote CF VM")

    def verify_local_cf_instantiation(self, device: sdv_device.SdvDevice):
        asserts.assert_equal(device.vm.implementation_info, "local CF VM")

    def verify_hw_instantiation(self, device: sdv_device.SdvDevice):
        asserts.assert_equal(device.vm.implementation_info, "hardware")

    def verify_stop_vm(self, device: sdv_device.SdvDevice):
        try:
            device.vm.stop()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to stop VM: {e}")

    def verify_start_vm(self, device: sdv_device.SdvDevice):
        try:
            device.vm.start()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to start VM: {e}")

        # Instance name after booting must match the one before the VM was
        # stopped.
        self._verify_instance_name_after_booting(device)

    def verify_stop_start_vm(self, device: sdv_device.SdvDevice):
        self.verify_stop_vm(device)
        self.verify_start_vm(device)

    def verify_restart_vm(self, device: sdv_device.SdvDevice):
        try:
            device.vm.restart()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to restart VM: {e}")

        # Instance name after booting must match the one before the VM was
        # restarted.
        self._verify_instance_name_after_booting(device)

    def verify_powerbtn_vm(self, device: sdv_device.SdvDevice):
        try:
            device.vm.powerbtn()
        except device_host_interaction.DeviceHostInteractionError as e:
            asserts.fail(f"Not possible to trigger powerbtn in VM: {e}")

    def verify_status_vm(self, device: sdv_device.SdvDevice):
        status = device.vm.status()
        asserts.assert_equal(
            status,
            device_host_interaction.VMStatus.RUNNING,
            msg=f"Expected VM status to be RUNNING, but got {status}.",
        )
