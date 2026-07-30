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

"""Custom Mock classes for SDV Host testing."""

from unittest import mock

from sdv_test_fw.host import ho_requests
from sdv_test_fw.host import qvm_manager


def MockCvdProxy():
    """A factory that returns a configured MagicMock mimicking a CvdProxy."""
    proxy = mock.MagicMock()
    # Default valid running status for CVD
    proxy.status.return_value = '[{"status": "Running"}]'
    return proxy


def MockQvmManager():
    """A factory that returns a configured MagicMock mimicking a QvmManager."""
    manager = mock.MagicMock()
    # Default valid PIDs and powerbtn commands for QVM
    manager.get_current_vm_pid.return_value = "1234"
    manager.get_stored_vm_pid.return_value = "1234"
    manager.get_device_enable_powerbtn_cmd.return_value = (
        "mock_enable_powerbtn_cmd"
    )
    manager.get_vm_status.return_value = qvm_manager.QvmStatus.RUNNING
    return manager


def MockHostOrchestrator():
    """A factory that returns a configured MagicMock mimicking a HostOrchestrator."""
    ho = mock.MagicMock()
    ho.status.return_value = ho_requests.CvdStatus(
        group="g1",
        name="cvd-1",
        status="Running",
        displays=[],
        webrtc_device_id="",
        adb_serial="",
        adb_port=0,
    )
    return ho
