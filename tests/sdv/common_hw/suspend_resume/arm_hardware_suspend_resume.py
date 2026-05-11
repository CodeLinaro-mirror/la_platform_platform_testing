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

import time
import logging

from sdv_test_fw.device import sdv_device
from sdv_test_fw.verification import polling

VEPSM_POWER_STATE_ON_COMMAND = 'vepsm power-state power-on'
VEPSM_POWER_STATE_ON_EXPECTED_OUTPUT = "Received power-state-report from VPM ON , reason HOST_REQUESTED"
VEPSM_POWER_STATE_PREPARE_RAM_COMMAND = 'vepsm power-state prepare ram'
VEPSM_POWER_STATE_PREPARE_RAM_EXPECTED_OUTPUT = "Received power-state-report from VPM WAIT_FOR_FINISH , reason HOST_REQUESTED"
VEPSM_POWER_STATE_FINISH_RAM_COMMAND = 'vepsm power-state finish ram'


def _trigger_suspend(device_session):
    device_session.send_command_and_wait_for_outputs(
        VEPSM_POWER_STATE_ON_COMMAND,
        [
            VEPSM_POWER_STATE_ON_EXPECTED_OUTPUT,
        ])
    device_session.send_command_and_wait_for_outputs(
        VEPSM_POWER_STATE_PREPARE_RAM_COMMAND,
        [
            VEPSM_POWER_STATE_PREPARE_RAM_EXPECTED_OUTPUT,
        ])
    device_session.send_command(
        VEPSM_POWER_STATE_FINISH_RAM_COMMAND)


def _wait_until_suspended(sdv_device: sdv_device.SdvDevice, timeout: int = 30):
    """Waits until the device is suspended."""
    logging.info(
        "Waiting for device %s (VM: %s) to suspend",
        sdv_device.info.instance_name,
        sdv_device.info.qvm_guest_name,
    )
    polling.wait_for_true(
        sdv_device.vm.is_suspended,
        timeout=timeout,
        assert_msg=(
            f"Device {sdv_device.info.instance_name} (VM:"
            f" {sdv_device.info.qvm_guest_name}) did not suspend"
        ),
    )
    logging.info(
        "Device %s (VM: %s) suspended successfully",
        sdv_device.info.instance_name,
        sdv_device.info.qvm_guest_name,
    )


def setup_devices(sdv_devices: list[sdv_device.SdvDevice]):
    """Performs one-time setup for devices before suspend/resume operations.

    This should be called in setup_class.
    """
    for sdv_device in sdv_devices:
        sdv_device.vm.prepare()


def setup_device(sdv_device: sdv_device.SdvDevice):
    """Performs one-time setup for a single device before suspend/resume operations."""
    setup_devices([sdv_device])


def suspend_and_resume_devices(
    sdv_devices: list[sdv_device.SdvDevice], extra_wait_in_suspend=0
):
    """
    Suspends multiple devices simultaneously and resumes them individually after waiting for
    input wait time.

    Note: requires preparing the VM in the setup_class: setup_device(s).
    """
    if not sdv_devices[0].info.is_hardware:
        raise Exception("Attempting to execute hardware suspend/resume in a non-hardware context. "
                        "Check logic, the standard CI environment (crosvm, CF) does not support this")

    sessions = [sdv_device.adb().interactive_session() for sdv_device in sdv_devices]
    for sdv_device, device_session in zip(sdv_devices, sessions):
        _trigger_suspend(device_session)
        _wait_until_suspended(sdv_device)

    # If any extra wait time is requested after suspend, sleep here.
    if extra_wait_in_suspend > 0:
        time.sleep(extra_wait_in_suspend)

    # resume for all devices and wait for confirmation
    for sdv_device, device_session in zip(sdv_devices, sessions):
        sdv_device.vm.powerbtn()
        device_session.expect_outputs(
            ["Received power-state-report from VPM SUSPEND_TO_RAM_EXIT , reason HOST_REQUESTED"])
        device_session.close()


def suspend_and_resume_device(
    sdv_device: sdv_device.SdvDevice, extra_wait_in_suspend=0
):
    suspend_and_resume_devices([sdv_device], extra_wait_in_suspend)
