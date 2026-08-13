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

import json
import unittest
from unittest import mock

from mobly import signals
from mobly.controllers.android_device_lib import service_manager
from sdv_telemetry_test_execution.build_flags import (
    BUILD_FLAGS_SERVICE_NAME,
    CONTAINERS,
    RequiresBuildFlagsDisabled,
    RequiresBuildFlagsEnabled,
    ensure_build_flags_service_registered,
)
from sdv_test_fw.device import sdv_device


def _create_mock_sdv_device(
    files_map: dict[str, str] | None = None, register_service: bool = True
) -> sdv_device.SdvDevice:
    """Creates a mock SdvDevice with a real Mobly ServiceManager and mock AndroidDevice."""
    mock_android_dev = mock.MagicMock()

    full_files_map = {
        f"/{container}/etc/build_flags.json": json.dumps({"flags": []})
        for container in CONTAINERS
    }
    if files_map:
        full_files_map.update(files_map)

    def _mock_shell(args: list[str]) -> bytes:
        if len(args) != 2 or args[0] != "cat":
            raise ValueError(
                f"Unexpected shell command '{args}'. Expected ['cat',"
                " '<path>']."
            )
        path = args[1]
        if path in full_files_map:
            return full_files_map[path].encode("utf-8")
        raise RuntimeError(f"File '{path}' does not exist")

    mock_android_dev.adb.shell.side_effect = _mock_shell

    mobly_services = service_manager.ServiceManager(mock_android_dev)
    mock_android_dev.services = mobly_services

    mock_sdv = mock.create_autospec(sdv_device.SdvDevice, instance=True)
    mock_sdv.services.return_value = mobly_services

    if register_service:
        ensure_build_flags_service_registered(mock_sdv)

    return mock_sdv


class _SampleTelemetryTest(object):

    def __init__(
        self,
        sdv_device: object | None = None,
        custom_device: object | None = None,
    ) -> None:
        self.sdv_device: object | None = sdv_device
        self.custom_device: object | None = custom_device

    @RequiresBuildFlagsEnabled(
        flags=["RELEASE_FLAG_SYSTEM_A", "RELEASE_FLAG_SYSTEM_B"],
        container="system",
        device_name="sdv_device",
    )
    def decorated_enabled_test(self):
        return "executed_enabled"

    @RequiresBuildFlagsDisabled(
        flags=["RELEASE_FLAG_VENDOR_C"],
        container="vendor",
        device_name="sdv_device",
    )
    def decorated_disabled_test(self):
        return "executed_disabled"

    @RequiresBuildFlagsEnabled(
        flags=["RELEASE_FLAG_SYSTEM_A"],
        container="system",
        device_name="custom_device",
    )
    def decorated_custom_device_test(self):
        return "executed_custom"

    @RequiresBuildFlagsEnabled(
        flags=["RELEASE_COMMON_FLAG"],
        container="system",
        device_name="sdv_device",
    )
    def decorated_common_flag_system_test(self):
        return "executed_system"

    @RequiresBuildFlagsDisabled(
        flags=["RELEASE_COMMON_FLAG"],
        container="vendor",
        device_name="sdv_device",
    )
    def decorated_common_flag_vendor_test(self):
        return "executed_vendor"

    @RequiresBuildFlagsEnabled(
        flags=["RELEASE_NON_BOOL_FLAG"],
        container="system",
        device_name="sdv_device",
    )
    def decorated_non_bool_flag_enabled_test(self):
        return "executed_non_bool_enabled"

    @RequiresBuildFlagsDisabled(
        flags=["RELEASE_NON_BOOL_FLAG"],
        container="system",
        device_name="sdv_device",
    )
    def decorated_non_bool_flag_disabled_test(self):
        return "executed_non_bool_disabled"

    @RequiresBuildFlagsEnabled(
        flags=["NON_EXISTENT_FLAG"],
        container="system",
        device_name="sdv_device",
    )
    def decorated_missing_flag_enabled_test(self):
        return "executed_missing_enabled"

    @RequiresBuildFlagsDisabled(
        flags=["NON_EXISTENT_FLAG"],
        container="system",
        device_name="sdv_device",
    )
    def decorated_missing_flag_disabled_test(self):
        return "executed_missing_disabled"


class BuildFlagsTest(unittest.TestCase):

    def setUp(self):
        self.system_json = json.dumps({
            "flags": [
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_A"},
                    "value": {"Val": {"BoolValue": True}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_B"},
                    "value": {"Val": {"BoolValue": True}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_COMMON_FLAG"},
                    "value": {"Val": {"BoolValue": True}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_NON_BOOL_FLAG"},
                    "value": {"Val": {"UnspecifiedValue": False}},
                },
            ]
        })
        self.vendor_json = json.dumps({
            "flags": [
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_VENDOR_C"},
                    "value": {"Val": {"BoolValue": False}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_COMMON_FLAG"},
                    "value": {"Val": {"BoolValue": False}},
                },
            ]
        })
        self.product_json = json.dumps({
            "flags": [{
                "flag_declaration": {"name": "RELEASE_FLAG_PRODUCT_D"},
                "value": {"Val": {"BoolValue": True}},
            }]
        })
        self.system_ext_json = json.dumps({
            "flags": [{
                "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_EXT_E"},
                "value": {"Val": {"BoolValue": False}},
            }]
        })
        self.all_containers_map = {
            "/system/etc/build_flags.json": self.system_json,
            "/vendor/etc/build_flags.json": self.vendor_json,
            "/product/etc/build_flags.json": self.product_json,
            "/system_ext/etc/build_flags.json": self.system_ext_json,
        }

    def test_ensure_build_flags_service_registered(self):
        mock_dev = _create_mock_sdv_device(
            self.all_containers_map, register_service=False
        )
        self.assertFalse(
            mock_dev.services().has_service_by_name(BUILD_FLAGS_SERVICE_NAME)
        )
        ensure_build_flags_service_registered(mock_dev)
        self.assertTrue(
            mock_dev.services().has_service_by_name(BUILD_FLAGS_SERVICE_NAME)
        )

        # Calling again should be idempotent
        ensure_build_flags_service_registered(mock_dev)
        self.assertTrue(
            mock_dev.services().has_service_by_name(BUILD_FLAGS_SERVICE_NAME)
        )

    def test_service_start_missing_file_raises_error(self):
        mock_android_dev = mock.MagicMock()

        def _mock_failing_shell(args: list[str]) -> bytes:
            if len(args) != 2 or args[0] != "cat":
                raise ValueError(
                    f"Unexpected shell command '{args}'. Expected ['cat',"
                    " '<path>']."
                )
            raise RuntimeError(f"File '{args[1]}' does not exist")

        mock_android_dev.adb.shell.side_effect = _mock_failing_shell
        mobly_services = service_manager.ServiceManager(mock_android_dev)
        mock_android_dev.services = mobly_services

        mock_sdv = mock.create_autospec(sdv_device.SdvDevice, instance=True)
        mock_sdv.services.return_value = mobly_services

        with self.assertRaises(RuntimeError):
            ensure_build_flags_service_registered(mock_sdv)

    def test_service_start_invalid_json_raises_json_decode_error(self):
        files_map = {"/system/etc/build_flags.json": "INVALID_JSON"}
        mock_dev = _create_mock_sdv_device(files_map, register_service=False)

        with self.assertRaises(json.JSONDecodeError):
            ensure_build_flags_service_registered(mock_dev)

    def test_service_is_alive(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        service = getattr(mock_dev.services(), BUILD_FLAGS_SERVICE_NAME)

        self.assertTrue(service.is_alive)

    def test_service_stop_clears_cached_flags(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        service = getattr(mock_dev.services(), BUILD_FLAGS_SERVICE_NAME)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)
        self.assertEqual(
            test_instance.decorated_enabled_test(), "executed_enabled"
        )

        service.stop()

        with self.assertRaises(RuntimeError):
            test_instance.decorated_enabled_test()

    def test_service_is_build_flag_enabled_success(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        service = getattr(mock_dev.services(), BUILD_FLAGS_SERVICE_NAME)

        self.assertTrue(
            service.is_build_flag_enabled(
                flag_name="RELEASE_FLAG_SYSTEM_A", container="system"
            )
        )
        self.assertFalse(
            service.is_build_flag_enabled(
                flag_name="RELEASE_FLAG_VENDOR_C", container="vendor"
            )
        )

    def test_service_is_build_flag_enabled_invalid_container(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        service = getattr(mock_dev.services(), BUILD_FLAGS_SERVICE_NAME)

        with self.assertRaises(ValueError):
            service.is_build_flag_enabled(
                flag_name="RELEASE_FLAG_SYSTEM_A", container="invalid_container"
            )

    def test_service_is_build_flag_enabled_missing_flag(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        service = getattr(mock_dev.services(), BUILD_FLAGS_SERVICE_NAME)

        self.assertFalse(
            service.is_build_flag_enabled(
                flag_name="MISSING_FLAG", container="system"
            )
        )

    def test_service_is_build_flag_enabled_non_bool_flag(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        service = getattr(mock_dev.services(), BUILD_FLAGS_SERVICE_NAME)

        self.assertFalse(
            service.is_build_flag_enabled(
                flag_name="RELEASE_NON_BOOL_FLAG", container="system"
            )
        )

    def test_requires_build_flags_enabled_decorator_success(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        self.assertEqual(
            test_instance.decorated_enabled_test(), "executed_enabled"
        )

    def test_requires_build_flags_enabled_decorator_skips_when_flag_disabled(
        self,
    ):
        json_content = json.dumps({
            "flags": [
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_A"},
                    "value": {"Val": {"BoolValue": True}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_B"},
                    "value": {"Val": {"BoolValue": False}},
                },
            ]
        })
        files_map = {"/system/etc/build_flags.json": json_content}
        mock_dev = _create_mock_sdv_device(files_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        with self.assertRaises(signals.TestSkip):
            test_instance.decorated_enabled_test()

    def test_requires_build_flags_disabled_decorator_success(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        self.assertEqual(
            test_instance.decorated_disabled_test(), "executed_disabled"
        )

    def test_requires_build_flags_disabled_decorator_skips_when_flag_enabled(
        self,
    ):
        vendor_json = json.dumps({
            "flags": [{
                "flag_declaration": {"name": "RELEASE_FLAG_VENDOR_C"},
                "value": {"Val": {"BoolValue": True}},
            }]
        })
        files_map = {"/vendor/etc/build_flags.json": vendor_json}
        mock_dev = _create_mock_sdv_device(files_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        with self.assertRaises(signals.TestSkip):
            test_instance.decorated_disabled_test()

    def test_requires_build_flags_container_isolation(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        # RELEASE_COMMON_FLAG is True in system container
        self.assertEqual(
            test_instance.decorated_common_flag_system_test(), "executed_system"
        )
        # RELEASE_COMMON_FLAG is False in vendor container
        self.assertEqual(
            test_instance.decorated_common_flag_vendor_test(), "executed_vendor"
        )

    def test_requires_build_flags_multi_device_isolation(self):
        dev1_json = json.dumps({
            "flags": [
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_A"},
                    "value": {"Val": {"BoolValue": True}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_B"},
                    "value": {"Val": {"BoolValue": True}},
                },
            ]
        })
        dev2_json = json.dumps({
            "flags": [
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_A"},
                    "value": {"Val": {"BoolValue": False}},
                },
                {
                    "flag_declaration": {"name": "RELEASE_FLAG_SYSTEM_B"},
                    "value": {"Val": {"BoolValue": True}},
                },
            ]
        })
        dev1 = _create_mock_sdv_device(
            {"/system/etc/build_flags.json": dev1_json}
        )
        dev2 = _create_mock_sdv_device(
            {"/system/etc/build_flags.json": dev2_json}
        )

        test1 = _SampleTelemetryTest(sdv_device=dev1)
        test2 = _SampleTelemetryTest(sdv_device=dev2)

        # Device 1 has the flag enabled
        self.assertEqual(test1.decorated_enabled_test(), "executed_enabled")
        # Device 2 has the flag disabled -> skips
        with self.assertRaises(signals.TestSkip):
            test2.decorated_enabled_test()

    def test_requires_build_flags_non_bool_flag_skips_when_enabled(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        with self.assertRaises(signals.TestSkip):
            test_instance.decorated_non_bool_flag_enabled_test()

    def test_requires_build_flags_non_bool_flag_runs_when_disabled(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        self.assertEqual(
            test_instance.decorated_non_bool_flag_disabled_test(),
            "executed_non_bool_disabled",
        )

    def test_requires_build_flags_missing_flag_skips_when_enabled(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        with self.assertRaises(signals.TestSkip):
            test_instance.decorated_missing_flag_enabled_test()

    def test_requires_build_flags_missing_flag_runs_when_disabled(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(sdv_device=mock_dev)

        self.assertEqual(
            test_instance.decorated_missing_flag_disabled_test(),
            "executed_missing_disabled",
        )

    def test_requires_build_flags_custom_device_name(self):
        mock_dev = _create_mock_sdv_device(self.all_containers_map)
        test_instance = _SampleTelemetryTest(custom_device=mock_dev)

        self.assertEqual(
            test_instance.decorated_custom_device_test(), "executed_custom"
        )

    def test_requires_build_flags_invalid_container_raises_value_error(self):
        with self.assertRaises(ValueError):
            RequiresBuildFlagsEnabled(
                flags=["RELEASE_FLAG_A"],
                container="invalid_container",
                device_name="sdv_device",
            )
        with self.assertRaises(ValueError):
            RequiresBuildFlagsDisabled(
                flags=["RELEASE_FLAG_A"],
                container="",
                device_name="sdv_device",
            )

    def test_requires_build_flags_missing_device_name_raises_value_error(self):
        with self.assertRaises(ValueError):
            RequiresBuildFlagsEnabled(
                flags=["RELEASE_FLAG_A"],
                container="system",
                device_name="",
            )
        with self.assertRaises(ValueError):
            RequiresBuildFlagsDisabled(
                flags=["RELEASE_FLAG_A"],
                container="system",
                device_name="",
            )

    def test_requires_build_flags_missing_flags_raises_value_error(self):
        with self.assertRaises(ValueError):
            RequiresBuildFlagsEnabled(
                flags=[], container="system", device_name="sdv_device"
            )
        with self.assertRaises(ValueError):
            RequiresBuildFlagsDisabled(
                flags=[], container="system", device_name="sdv_device"
            )

    def test_requires_build_flags_missing_device_attribute_raises_attribute_error(
        self,
    ):
        test_instance = _SampleTelemetryTest()
        delattr(test_instance, "sdv_device")

        with self.assertRaises(AttributeError):
            test_instance.decorated_enabled_test()

    def test_requires_build_flags_none_device_raises_value_error(self):
        test_instance = _SampleTelemetryTest(sdv_device=None)

        with self.assertRaises(ValueError):
            test_instance.decorated_enabled_test()

    def test_requires_build_flags_invalid_device_type_raises_type_error(self):
        test_instance = _SampleTelemetryTest(sdv_device="not_an_sdv_device")

        with self.assertRaises(TypeError):
            test_instance.decorated_enabled_test()
