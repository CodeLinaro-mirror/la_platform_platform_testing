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

"""Device Host Interaction (DHI) Factory.

The controller instantiation depends on the architecture of the device.

We consider the following scenarios:

1) It is a CF VM
  a) It is local execution
  a) It is remote execution
2) It is a HW VM
"""

from sdv_test_fw import context
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.dhi import hardware_dhi
from sdv_test_fw.dhi import host_vm_manager_factory
from sdv_test_fw.dhi import local_cuttlefish_dhi
from sdv_test_fw.dhi import remote_cuttlefish_dhi


def create_dhi_controller(adb_device, device_info, user_params):
    """Instantiates and returns the appropriate DHI controller for the device.

    This factory method resolves the right Device Host Interaction
    implementation (Local CF, Remote CF, or HW) based on the device's
    architecture and the test environment. It injects the singleton host VM
    manager into the controller.

    Args:
        adb_device: The SdvAdb object used to interact with the device.
        device_info: The SdvInfo object containing device architecture details.
        user_params: The Mobly test user parameters dictionary.

    Returns:
        An instance of a subclass of DeviceHostInteraction.

    Raises:
        DeviceHostInteractionError: If the underlying host VM manager creation
        fails.
    """
    # Ensure the singleton host_vm_manager is retrieved (or created)
    host_vm_manager = host_vm_manager_factory.get_host_vm_manager(
        device_info, user_params
    )

    if device_info.is_hardware:
        adb_device.log().info('[DHI] Hardware DHI controller')
        return hardware_dhi.HardwareDHI(
            adb_device, device_info, host_vm_manager
        )

    if device_info.is_cuttlefish:
        # CF VMs are managed differently locally and in CI/CD.
        if context.is_local_run(user_params):
            adb_device.log().info('[DHI] Local Cuttlefish DHI controller')
            return local_cuttlefish_dhi.LocalCuttlefishDHI(
                adb_device, device_info, host_vm_manager
            )

        adb_device.log().info('[DHI] Remote Cuttlefish DHI controller')
        return remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            adb_device,
            device_info,
            host_vm_manager,
            context.is_multivm_request(user_params),
        )

    raise device_host_interaction.DeviceHostInteractionError(
        'Unknown device architecture.'
    )
