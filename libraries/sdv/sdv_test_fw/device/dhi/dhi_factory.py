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

import logging
from sdv_test_fw import context
from sdv_test_fw.device.dhi import device_host_interaction
from sdv_test_fw.device.dhi import hardware_dhi
from sdv_test_fw.device.dhi import local_cuttlefish_dhi
from sdv_test_fw.device.dhi import remote_cuttlefish_dhi
from sdv_test_fw.host import cvd
from sdv_test_fw.host import host_orchestrator

# Private singleton instance. The host manager is common to all
# devices so it is only required to be instantiated once.
_host_manager = None


def get_host_manager(device_info, user_params):
    """Returns the singleton host manager based on the environment.

    This method creates and caches a single host manager instance to be shared
    across all devices in the test run, avoiding multiple redundant connections.

    Args:
        device_info: The SdvInfo object containing device architecture details.
        user_params: The Mobly test user parameters dictionary.

    Returns:
        The instantiated host manager object (e.g., CvdProxy, HostOrchestrator)
        or None if the architecture does not yet support a shared host manager.

    Raises:
        DeviceHostInteractionError: If it is a remote CF execution and
        'ho_base_url' is missing from user_params.
    """
    global _host_manager
    if _host_manager is not None:
        return _host_manager

    # TODO(459765584): Add host manager for HW.
    if not device_info.is_cuttlefish:
        logging.info('[DHI] No host manager for HW')
        return None

    if context.is_local_run(user_params):
        logging.info('[DHI] Local CF host manager: CvdProxy')
        _host_manager = cvd.CvdProxy()
    else:
        # Requires a Host Orchestrator URL that should be provided by user_params
        logging.info('[DHI] Remote CF host manager: Host Orchestrator')
        ho_api_url = user_params.get('ho_base_url')
        if not ho_api_url:
            raise device_host_interaction.DeviceHostInteractionError(
                'Remote CF execution requires ho_base_url in user_params.'
                ' Please ensure the test is being run in the right environment'
                ' and setup.'
            )
        _host_manager = host_orchestrator.HostOrchestrator(ho_api_url)

    return _host_manager


def create_dhi_controller(adb_device, device_info, user_params):
    """Instantiates and returns the appropriate DHI controller for the device.

    This factory method resolves the right Device Host Interaction
    implementation
    (Local CF, Remote CF, or HW) based on the device's architecture and the test
    environment. It injects the singleton host manager into the controller.

    Args:
        adb_device: The SdvAdb object used to interact with the device.
        device_info: The SdvInfo object containing device architecture details.
        user_params: The Mobly test user parameters dictionary.

    Returns:
        An instance of a subclass of DeviceHostInteraction.

    Raises:
        DeviceHostInteractionError: If the underlying host manager creation
        fails.
    """
    # Ensure the singleton host_manager is retrieved (or created)
    host_manager = get_host_manager(device_info, user_params)

    if device_info.is_cuttlefish:
        # CF VMs are managed differently locally and in CI/CD.
        if context.is_local_run(user_params):
            adb_device.log().info('Local Cuttlefish DHI controller')
            return local_cuttlefish_dhi.LocalCuttlefishDHI(
                adb_device, device_info, host_manager
            )

        adb_device.log().info('Remote Cuttlefish DHI controller')
        return remote_cuttlefish_dhi.RemoteCuttlefishDHI(
            adb_device,
            device_info,
            host_manager,
            context.is_multivm_request(user_params),
        )

    # Hardware scenario
    adb_device.log().info('Hardware DHI controller')
    return hardware_dhi.HardwareDHI(adb_device, device_info, host_manager)
