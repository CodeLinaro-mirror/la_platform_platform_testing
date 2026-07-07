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

"""Execution context helpers for the SDV test framework."""

from typing import Any, Dict


def is_local_run(user_params: Dict[str, Any]) -> bool:
    """Checks if the test execution environment is local.

    Relies on the 'env' user parameter existing and being set to 'local'.
    When running tests locally, ensure that the test uses the testbed that
    sets this parameter: "*_local.yaml"

    Args:
        user_params: The Mobly test user parameters dictionary.

    Returns:
        bool: True if the test is running locally, False otherwise.
    """
    return user_params.get('env') == 'local'


def is_multivm_request(user_params: Dict[str, Any]) -> bool:
    """Checks if the test execution environment targets multiple VMs.

    Args:
        user_params: The Mobly test user parameters dictionary.

    Returns:
        bool: True if the test requires more than one device, False otherwise.
    """
    return user_params.get('number_of_devices', 1) > 1
