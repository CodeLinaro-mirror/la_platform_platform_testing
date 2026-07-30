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

"""Factory functions and data models for Host Orchestrator API interaction."""

import dataclasses
from typing import Any, Dict, List, Optional

from sdv_test_fw.host import api_client
from sdv_test_fw.host import cvd_common

# ==============================================================================
# Data Models
# ==============================================================================


@dataclasses.dataclass(frozen=True)
class Cvd:
    """Represents a Virtual Instance on the host.

    Attributes:
        group: The group name of the CVD.
        name: The specific name of the CVD.
    """

    group: str
    name: str

    @classmethod
    def from_json(cls, data: Dict[str, Any]):
        return cls(group=data.get("group", ""), name=data.get("name", ""))


@dataclasses.dataclass(frozen=True)
class Operation:
    """Represents a long-running operation on the host.

    Attributes:
        name: The unique name of the operation.
        done: Boolean indicating if the operation has finished.
    """

    name: str
    done: bool

    @classmethod
    def from_json(cls, data: Dict[str, Any]):
        return cls(name=data.get("name", ""), done=data.get("done", False))


@dataclasses.dataclass(frozen=True)
class CvdStatus:
    """Represents the status and details of a CVD.

    Attributes:
        group: The group name the instance belongs to.
        name: Identifier within a group.
        status: The status string of the CVD (e.g. 'Running', 'Stopped', etc.).
        displays: A list of displays associated with the CVD.
        webrtc_device_id: The WebRTC device ID.
        adb_serial: The ADB serial of the CVD.
        adb_port: The ADB port of the CVD.
    """

    group: str
    name: str
    status: str
    displays: List[str]
    webrtc_device_id: str
    adb_serial: str
    adb_port: int

    @classmethod
    def from_json(cls, data: Dict[str, Any]):
        if "cvds" in data and isinstance(data["cvds"], list) and data["cvds"]:
            data = data["cvds"][0]
        return cls(
            group=data.get("group", ""),
            name=data.get("name", ""),
            status=data.get("status", ""),
            displays=data.get("displays", []),
            webrtc_device_id=data.get("webrtc_device_id", ""),
            adb_serial=data.get("adb_serial", ""),
            adb_port=data.get("adb_port", 0),
        )


# ==============================================================================
# Request Factories
# ==============================================================================


def list_cvds() -> api_client.ApiRequest:
    """Returns the ApiRequest to list all active cvds."""
    return api_client.ApiRequest(path="cvds", method=api_client.HttpMethod.GET)


def cvd_status(group: str, name: str) -> api_client.ApiRequest:
    """Returns the ApiRequest to get the status of a specific cvd."""
    return api_client.ApiRequest(
        path=f"cvds/{group}/{name}",
        method=api_client.HttpMethod.GET,
    )


def get_operation(operation_name: str) -> api_client.ApiRequest:
    """Returns the ApiRequest to get the status of an operation."""
    # Handle cases where operation_name might already include the prefix
    path = (
        operation_name
        if operation_name.startswith("operations/")
        else f"operations/{operation_name}"
    )
    return api_client.ApiRequest(path=path, method=api_client.HttpMethod.GET)


def cvd_action(
    group: str,
    name: str,
    action: cvd_common.CvdAction,
    payload: Optional[Dict[str, Any]] = None,
) -> api_client.ApiRequest:
    """Returns the ApiRequest for a specific cvd action."""
    return api_client.ApiRequest(
        path=f"cvds/{group}/{name}/:{action.value}",
        method=api_client.HttpMethod.POST,
        payload=payload,
    )
