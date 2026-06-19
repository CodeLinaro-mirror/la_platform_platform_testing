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

import logging

from sdv_test_fw import context
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.host import cvd
from sdv_test_fw.host import host_orchestrator
from sdv_test_fw.host import qvm_manager

# Private singleton instance. The host VM manager is common to all devices so it
# is only required to be instantiated once per test execution.
_host_vm_manager = None


def get_host_vm_manager(device_info=None, user_params=None):
    """Returns the singleton host VM manager based on the environment.

    This method creates and caches a single host VM manager instance to be
    shared across all devices in the test run, avoiding multiple redundant
    connections.

    Arguments are optional for subsequent calls after the host VM manager has
    been initialized.

    Args:
        device_info: The SdvInfo object containing device architecture details.
        user_params: The Mobly test user parameters dictionary.

    Returns:
        The instantiated host VM manager object (e.g., CvdProxy,
        HostOrchestrator) or None if the architecture does not yet support a
        shared host VM manager.

    Raises:
        DeviceHostInteractionError: If called for the first time without
        required arguments or if it is a remote CF execution and
        'ho_base_url' is missing from user_params.
    """
    global _host_vm_manager
    if _host_vm_manager is not None:
        return _host_vm_manager

    if device_info is None or user_params is None:
        raise device_host_interaction.DeviceHostInteractionError(
            'device_info and user_params must be provided on the first call '
            'to get_host_vm_manager.'
        )

    if device_info.is_hardware:
        logging.info('[DHI] HW host VM manager: QvmManager')
        _host_vm_manager = qvm_manager.QvmManager(
            hypervisor_ip=device_info.ip,
            is_local_run=context.is_local_run(user_params),
        )
        _host_vm_manager.connect()

    elif device_info.is_cuttlefish:
        if context.is_local_run(user_params):
            logging.info('[DHI] Local CF host VM manager: CvdProxy')
            _host_vm_manager = cvd.CvdProxy()
        else:
            # Requires a Host Orchestrator URL that should be provided by user_params
            logging.info('[DHI] Remote CF host VM manager: Host Orchestrator')
            ho_api_url = user_params.get('ho_base_url')
            if not ho_api_url:
                raise device_host_interaction.DeviceHostInteractionError(
                    'Remote CF execution requires ho_base_url in user_params.'
                    ' Please ensure the test is being run in the right'
                    ' environment and setup.'
                )
            _host_vm_manager = host_orchestrator.HostOrchestrator(ho_api_url)

    return _host_vm_manager


def cleanup_host_vm_manager():
    """Cleans up the host VM manager singleton.

    Disconnects the host VM manager if it supports disconnection and resets the
    singleton instance to None.
    """
    global _host_vm_manager
    if _host_vm_manager is None:
        return

    logging.info('[DHI] Cleaning up host VM manager')

    if hasattr(_host_vm_manager, 'disconnect'):
        _host_vm_manager.disconnect()

    _host_vm_manager = None
