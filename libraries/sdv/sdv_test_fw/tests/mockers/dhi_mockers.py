# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

"""Custom Mock classes for SDV DHI testing."""

from unittest import mock

from sdv_test_fw.dhi import device_host_interaction


def MockDhi():
    """A factory that returns a configured MagicMock mimicking a DeviceHostInteraction object."""
    dhi = mock.MagicMock(spec=device_host_interaction.DeviceHostInteraction)

    # Configure sensible defaults so the mock doesn't crash downstream logic
    # that expects specific types (like booleans or enums).
    dhi.status.return_value = device_host_interaction.VMStatus.RUNNING
    dhi.is_running.return_value = True

    return dhi
