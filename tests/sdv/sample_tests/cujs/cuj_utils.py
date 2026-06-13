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

from sdv_test_fw.verification import polling


def _check_service_bundle_state(sdv_device, qin, expected_state):
    try:
        output = sdv_device.execute_shell_command(
            f"sdv_service_bundle state '{qin}'"
        )
        return expected_state in output
    except Exception:
        return False


def wait_and_verify_service_bundle_state(
    sdv_device,
    qin,
    expected_state="STARTED",
    assert_msg="Service Bundle did not reach expected state within timeout",
    poll_interval=polling.POLL_INTERVAL,
    timeout=polling.DEFAULT_TIMEOUT,
):
    """Polls the sdv_service_bundle CLI until the bundle reaches the expected state.

    Args:
        sdv_device: The Mobly AndroidDevice object.
        qin: The Qualified Instance Name of the service bundle.
        expected_state: The expected state string (e.g. "STARTED").
        assert_msg: Error message displayed when state is not reached.
        poll_interval: The time in seconds to wait between consecutive checks.
        timeout: The maximum time in seconds to wait.
    """
    polling.wait_for_true(
        _check_service_bundle_state,
        sdv_device,
        qin,
        expected_state,
        timeout=timeout,
        assert_msg=assert_msg,
        poll_interval=poll_interval,
    )
