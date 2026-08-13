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

"""Build flags helper and annotations for SDV telemetry tests."""

import functools
import json
from typing import (
    Any,
    Callable,
    Concatenate,
    Dict,
    List,
    Optional,
    ParamSpec,
    TYPE_CHECKING,
    Tuple,
    TypeVar,
    override,
)

from mobly import signals
from mobly.controllers import android_device as mobly_android_device
from mobly.controllers.android_device_lib.services import base_service
from sdv_test_fw.device import sdv_device

if TYPE_CHECKING:
    # Mobly's BaseService does not have type annotations on its `is_alive` property,
    # causing static type checkers (like Pyright) to infer a return type of `None`
    # and flag incompatible override errors when subclasses return `bool`.
    # This stub provides static typing contracts during type checking while using
    # the real BaseService at runtime.
    class _BaseService:
        _device: mobly_android_device.AndroidDevice

        def __init__(
            self,
            device: mobly_android_device.AndroidDevice,
            configs: Any = None,
        ) -> None:
            ...

        @property
        def is_alive(self) -> bool:
            ...

        def start(self) -> None:
            ...

        def stop(self) -> None:
            ...

else:
    _BaseService = base_service.BaseService

SelfT = TypeVar("SelfT")
P = ParamSpec("P")
R = TypeVar("R")

BUILD_FLAGS_SERVICE_NAME = "sdv_telemetry_build_flags"

CONTAINERS: Tuple[str, ...] = (
    "system",
    "system_ext",
    "product",
    "vendor",
)


def ensure_build_flags_service_registered(device: sdv_device.SdvDevice) -> None:
    """Registers the _BuildFlagsService on the device's service manager if it isn't already registered."""
    services = device.services()
    if not services.has_service_by_name(BUILD_FLAGS_SERVICE_NAME):
        services.register(BUILD_FLAGS_SERVICE_NAME, _BuildFlagsService)


class _BuildFlagsService(_BaseService):
    """Mobly service for querying and caching release build flags per container on a device."""

    _flags_by_container: Optional[Dict[str, Dict[str, bool]]] = None

    @property
    @override
    def is_alive(self) -> bool:
        return True

    @override
    def start(self) -> None:
        super().start()

        flags_by_container: Dict[str, Dict[str, bool]] = {}
        for container in CONTAINERS:
            json_path = f"/{container}/etc/build_flags.json"
            data = json.loads(self._device.adb.shell(["cat", json_path]))
            flags: Dict[str, bool] = {}
            for flag_entry in data.get("flags", []):
                flag_name = flag_entry["flag_declaration"]["name"]
                value_container = flag_entry["value"]["Val"]
                if "BoolValue" not in value_container:
                    continue
                value = value_container["BoolValue"]
                assert type(value) is bool
                flags[flag_name] = value

            flags_by_container[container] = flags

        self._flags_by_container = flags_by_container

    @override
    def stop(self) -> None:
        super().stop()

        self._flags_by_container = None

    def is_build_flag_enabled(self, *, flag_name: str, container: str) -> bool:
        """Returns True if the specified build flag is enabled in the given container.

        If the build flag is not found on the device container (e.g. not
        declared,
        redacted, non-boolean, or not present), it is treated as disabled
        (returns False).
        """
        if container not in CONTAINERS:
            raise ValueError(
                f"Invalid container '{container}'. Must be one of"
                f" {list(CONTAINERS)}"
            )
        if self._flags_by_container is None:
            raise RuntimeError(
                "_BuildFlagsService has not been started or has been stopped."
            )
        container_flags = self._flags_by_container.get(container, {})
        return container_flags.get(flag_name, False)


class _RequiresBuildFlagsBase(object):
    """Base decorator class for build flag test annotations."""

    def __init__(
        self,
        *,
        flags: List[str],
        container: str,
        device_name: str,
        expected_enabled: bool,
    ):
        if not flags:
            raise ValueError(
                "flags parameter must be specified and non-empty for"
                f" @{self.__class__.__name__}"
            )
        if container not in CONTAINERS:
            raise ValueError(
                f"Invalid container '{container}' for"
                f" @{self.__class__.__name__}. Must be one of"
                f" {list(CONTAINERS)}"
            )
        if not device_name:
            raise ValueError(
                "device_name parameter must be specified and non-empty for"
                f" @{self.__class__.__name__}"
            )

        self._flags = flags
        self._container = container
        self._device_name = device_name
        self._expected_enabled = expected_enabled

    def __call__(
        self, func: Callable[Concatenate[SelfT, P], R]
    ) -> Callable[Concatenate[SelfT, P], R]:
        @functools.wraps(func)
        def wrapper(
            self_instance: SelfT, *args: P.args, **kwargs: P.kwargs
        ) -> R:
            if not hasattr(self_instance, self._device_name):
                raise AttributeError(
                    f"Test class instance '{self_instance.__class__.__name__}'"
                    f" has no attribute '{self._device_name}' specified for"
                    f" @{self.__class__.__name__}"
                )
            device = getattr(self_instance, self._device_name)
            if device is None:
                raise ValueError(
                    f"Attribute '{self._device_name}' on"
                    f" '{self_instance.__class__.__name__}' is None"
                )
            if not isinstance(device, sdv_device.SdvDevice):
                raise TypeError(
                    f"Attribute '{self._device_name}' on"
                    f" '{self_instance.__class__.__name__}' is not an SdvDevice"
                    f" (got {type(device).__name__})"
                )

            for flag in self._flags:
                service = getattr(device.services(), BUILD_FLAGS_SERVICE_NAME)
                is_enabled = service.is_build_flag_enabled(
                    flag_name=flag, container=self._container
                )
                if is_enabled != self._expected_enabled:
                    raise signals.TestSkip(
                        f"Build flag '{flag}' in container '{self._container}'"
                        f" is {'enabled' if is_enabled else 'disabled'}."
                        f" Skipping test '{func.__name__}'."
                    )
            return func(self_instance, *args, **kwargs)

        return wrapper


class RequiresBuildFlagsEnabled(_RequiresBuildFlagsBase):
    """Skips the test if any of the specified build flags are disabled.

    Args:
        flags: The list of build flags that are required to be enabled (e.g.
          ['RELEASE_CAR_SDV_TELEMETRY_STATS_PUBLISHER']).
        container: The build flag container ('system', 'system_ext', 'product',
          'vendor'). This is necessary because build flags may have different
          values depending on the partition.
        device_name: The attribute name on the test instance holding the
          SdvDevice object (e.g. 'sdv_device').

    Example:
        @RequiresBuildFlagsEnabled(
            flags=['RELEASE_CAR_SDV_TELEMETRY_STATS_PUBLISHER'],
            container='system',
            device_name='sdv_device',
        )
    """

    def __init__(
        self,
        *,
        flags: List[str],
        container: str,
        device_name: str,
    ):
        super().__init__(
            flags=flags,
            container=container,
            device_name=device_name,
            expected_enabled=True,
        )


class RequiresBuildFlagsDisabled(_RequiresBuildFlagsBase):
    """Skips the test if any of the specified build flags are enabled.

    Args:
        flags: The list of build flags that are required to be disabled (e.g.
          ['RELEASE_CAR_SDV_TELEMETRY_STATS_PUBLISHER']).
        container: The build flag container ('system', 'system_ext', 'product',
          'vendor'). This is necessary because build flags may have different
          values depending on the partition.
        device_name: The attribute name on the test instance holding the
          SdvDevice object (e.g. 'sdv_device').

    Example:
        @RequiresBuildFlagsDisabled(
            flags=['RELEASE_CAR_SDV_TELEMETRY_STATS_PUBLISHER'],
            container='system',
            device_name='sdv_device',
        )
    """

    def __init__(
        self,
        *,
        flags: List[str],
        container: str,
        device_name: str,
    ):
        super().__init__(
            flags=flags,
            container=container,
            device_name=device_name,
            expected_enabled=False,
        )
