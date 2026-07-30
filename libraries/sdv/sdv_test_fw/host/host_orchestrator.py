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

"""Client for interacting with the Android Host Orchestrator service."""

from typing import Any, Dict, List, Optional

from mobly import signals
from sdv_test_fw.host import api_client
from sdv_test_fw.host import cvd_common
from sdv_test_fw.host import ho_requests
from sdv_test_fw.verification import polling


class HostOrchestratorError(signals.ControllerError):
    """Base exception for all Host Orchestrator errors."""


class HostOrchestrator:
    """Interacts with the CF VM through Host Orchestrator API.

    This client manages the lifecycle and actions of Cuttlefish Virtual Devices
    (CVDs)
    running on a host. It handles retrieving device lists, executing actions
    like
    start/stop, and polling for operation completion.
    """

    DEFAULT_ACTION_TIMEOUT = 30

    def __init__(self, host_orchestrator_url: str):
        """Initializes the Host Orchestrator client.

        Args:
            host_orchestrator_url: The root URL of the Host Orchestrator
              service.
        """
        self._api_client = api_client.ApiClient(host_orchestrator_url)
        # Lazy initialization: _cvds is None until the first request needs it.
        self._cvds = None

    # ==========================================================================
    # Public Interface
    # ==========================================================================

    def powerbtn(self, device_index: int):
        """Simulates a power button press on a specific CVD.

        Args:
            device_index: The zero-based index of the device in the host's
              device list.

        Raises:
            HostOrchestratorError: If the device_index is out of bounds,
            the API request fails, or the operation times out.
        """
        self._perform_action(device_index, cvd_common.CvdAction.POWER_BUTTON)

    def start(self, device_index: int):
        """Starts a stopped CVD.

        Args:
            device_index: The zero-based index of the device in the host's
              device list.

        Raises:
            HostOrchestratorError: If the device_index is out of bounds,
            the API request fails, or the operation times out.
        """
        # Start action takes at least 50 seconds to perform in some targets. We
        # need to increase the timeout to avoid triggering error.
        self._perform_action(
            device_index, cvd_common.CvdAction.START, payload={}, timeout=90
        )

    def stop(self, device_index: int):
        """Stops a running CVD.

        Args:
            device_index: The zero-based index of the device in the host's
              device list.

        Raises:
            HostOrchestratorError: If the device_index is out of bounds,
            the API request fails, or the operation times out.
        """
        self._perform_action(device_index, cvd_common.CvdAction.STOP)

    def restart(self, device_index: int):
        """Restarts a running CVD.

        Args:
            device_index: The zero-based index of the device in the host's
              device list.

        Raises:
            HostOrchestratorError: If the device_index is out of bounds,
            the API request fails, or the operation times out.
        """
        # Restart action takes at least 50 seconds to perform in some targets.
        # We need to increase the timeout to avoid triggering error.
        self._perform_action(
            device_index, cvd_common.CvdAction.RESTART, timeout=90
        )

    def status(self, device_index: int) -> ho_requests.CvdStatus:
        """Retrieves the status and details of a specific CVD.

        Args:
            device_index: The zero-based index of the device in the host's
              device list.

        Returns:
            A CvdStatus object containing the status and details of the CVD.
            The status string inside CvdStatus can be one of:
              - "Unspecified"
              - "Preparing"
              - "Starting"
              - "Running"
              - "Stopping"
              - "Stopped"
              - "Prepare Failed"
              - "Boot Failed"
              - "Unreachable"
              - "Cancelled"

        Raises:
            HostOrchestratorError: If the device_index is out of bounds or
            the API request fails.
        """
        try:
            cvd = self._get_device_cvd(device_index)
            response = self._api_client.execute(
                ho_requests.cvd_status(group=cvd.group, name=cvd.name)
            )
            return ho_requests.CvdStatus.from_json(response)
        except api_client.ApiClientError as e:
            raise HostOrchestratorError(
                f"Failed to get status of device {device_index}: {e}"
            ) from e

    # ==========================================================================
    # Internal Logic
    # ==========================================================================

    def _load_cvds(self):
        """Fetches the list of CVDs from the host and caches them locally.

        This method performs a lazy load; if `self._cvds` is already populated,
        it returns immediately. If the server returns an empty list or invalid
        response, this method raises an exception.

        Raises:
            HostOrchestratorError: If the network request fails, the response
            format is invalid, or the host reports zero CVDs.
        """
        if self._cvds is not None:
            return

        try:
            response = self._api_client.execute(ho_requests.list_cvds())
        except api_client.ApiClientError as e:
            raise HostOrchestratorError(f"Error listing CVDs: {e}") from e

        if not response or "cvds" not in response:
            raise HostOrchestratorError(
                f"Failed to get device CVD. Invalid response: {response}"
            )

        cvds = [ho_requests.Cvd.from_json(item) for item in response["cvds"]]

        # Explicit verification: Fail fast if the list is empty
        if not cvds:
            raise HostOrchestratorError(
                "Failed to get device CVD. No CVDs found."
            )

        # Cache the result only if valid
        self._cvds = cvds

    def _get_device_cvd(self, device_index: int) -> ho_requests.Cvd:
        """Retrieves the cached CVD object for the given index.

        Ensures the local cache is populated before access.

        Args:
            device_index: The zero-based index of the device.

        Returns:
            The Cvd object corresponding to the index.

        Raises:
            HostOrchestratorError: If the device_index is outside the range of
            available CVDs, or if fetching the device list fails.
        """
        self._load_cvds()

        # Access internal variable directly, guarded by _load_cvds
        if not (0 <= device_index < len(self._cvds)):
            raise HostOrchestratorError(
                f"device_index {device_index} is out of bounds. Found"
                f" {len(self._cvds)} CVDs."
            )

        return self._cvds[device_index]

    def _perform_action(
        self,
        device_index: int,
        action: cvd_common.CvdAction,
        payload: Optional[Dict[str, Any]] = None,
        timeout: int = DEFAULT_ACTION_TIMEOUT,
    ):
        """Executes a generic action on a CVD and waits for completion.

        This method resolves the target device, sends the action request, and
        polls the resulting operation until it completes or times out.

        Args:
            device_index: The zero-based index of the target device.
            action: The CvdAction enum member indicating the action to perform.
            payload: Optional dictionary payload to include in the request body.
            timeout: The maximum time in seconds to wait for the operation to
              complete.

        Raises:
            HostOrchestratorError: If the device_index is invalid, the action
            request fails, or the operation times out.
        """
        try:
            # 1. Resolve target CVD
            cvd = self._get_device_cvd(device_index)

            # 2. Execute Request
            response = self._api_client.execute(
                ho_requests.cvd_action(
                    group=cvd.group,
                    name=cvd.name,
                    action=action,
                    payload=payload,
                )
            )
            operation = ho_requests.Operation.from_json(response)

            # 3. Wait for Completion
            # We use wait_and_return_result so we can raise a TimeoutError
            # instead of the default assert raised if we use wait_for_true.
            result = polling.wait_and_return_result(
                self._poll_operation_completion, operation.name, timeout=timeout
            )

            if result is None:
                raise HostOrchestratorError(
                    f"Operation {operation.name} timed out"
                )

        except api_client.ApiClientError as e:
            raise HostOrchestratorError(
                f"Failed to execute action {action.name} on device"
                f" {device_index}: {e}"
            ) from e

    def _poll_operation_completion(self, operation_name: str) -> Optional[bool]:
        """Checks the status of a long-running operation.

        Args:
            operation_name: The unique identifier of the operation to check.

        Returns:
            True if the operation is marked as 'done'.
            None if the operation is still in progress (to continue polling).

        Raises:
            HostOrchestratorError: If the network request to fetch the operation
            status fails.
        """
        try:
            response = self._api_client.execute(
                ho_requests.get_operation(operation_name)
            )
        except api_client.ApiClientError as e:
            raise HostOrchestratorError(
                f"Failed to check operation {operation_name}: {e}"
            ) from e

        operation = ho_requests.Operation.from_json(response)

        # wait_and_return_result continues polling while the return value is None.
        if operation.done:
            return True
        return None
