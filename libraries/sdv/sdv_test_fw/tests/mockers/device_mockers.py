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

"""Custom Mock classes for SDV Device testing."""

from unittest import mock

from mockers import dhi_mockers
from mockers import session_mockers

DEFAULT_MOCK_SERIAL = "192.168.1.100:5555"
DEFAULT_MOCK_BUILD_FLAVOR = "sdv_core_cf-userdebug"
DEFAULT_MOCK_BUILD_VERSION = "1.0.0"
DEFAULT_MOCK_HW_LAB = "false"
DEFAULT_MOCK_IS_HARDWARE = False
DEFAULT_MOCK_IS_CUTTLEFISH = True
DEFAULT_MOCK_INSTANCE_NUMBER = 1
DEFAULT_MOCK_INSTANCE_NAME = "instance1"
DEFAULT_MOCK_QVM_GUEST_NAME = "sdv-1"


def MockAndroidDevice():
    """A factory that returns a configured MagicMock mimicking an AndroidDevice.

    This pre-configures standard device attributes (like serial) and configures
    internal property fetching so that SdvProperty and SdvInfo can parse without
    requiring explicit patches in every test.
    """
    android_device = mock.MagicMock()
    android_device.serial = DEFAULT_MOCK_SERIAL
    android_device.services = mock.MagicMock()

    # Use a raw Python dict for the properties to eliminate boilerplate conditionals
    android_device.mock_properties = {
        "ro.build.flavor": DEFAULT_MOCK_BUILD_FLAVOR,
        "ro.build.version": DEFAULT_MOCK_BUILD_VERSION,
    }

    # Map the adb query directly to the dict's get method (returning "" if missing)
    android_device.adb.getprop.side_effect = (
        lambda prop: android_device.mock_properties.get(
            prop.value if hasattr(prop, "value") else prop, ""
        )
    )

    return android_device


def MockSdvAdb():
    """A factory that returns a configured MagicMock mimicking an SdvAdb."""
    sdv_adb = mock.MagicMock()
    sdv_adb.mock_properties = {
        "ro.build.flavor": DEFAULT_MOCK_BUILD_FLAVOR,
        "ro.build.version": DEFAULT_MOCK_BUILD_VERSION,
        "ro.boot.sdv.hw_lab": DEFAULT_MOCK_HW_LAB,
        "ro.boot.sdv.instance_name": DEFAULT_MOCK_INSTANCE_NAME,
    }
    sdv_adb.prop.get.side_effect = lambda prop: sdv_adb.mock_properties.get(
        prop.value if hasattr(prop, "value") else prop, ""
    )
    sdv_adb.getprop.side_effect = lambda prop: sdv_adb.mock_properties.get(
        prop.value if hasattr(prop, "value") else prop, ""
    )
    sdv_adb.get_current_device_timestamp.return_value = "01-01 00:00:00.000"
    sdv_adb.grep_from_logcat.return_value = (
        "sdv_vpm::power_state: sdv_vpm_agent has resumed successfully"
    )
    sdv_adb.get_device_serial.return_value = DEFAULT_MOCK_SERIAL
    sdv_adb.interactive_session.return_value = (
        session_mockers.MockInteractiveSession()
    )
    return sdv_adb


def MockSdvDevice():
    """A factory that returns a configured MagicMock mimicking an SdvDevice."""
    sdv_device = mock.MagicMock()

    # Configure adb method to return a mock mimicking SdvAdb
    adb_mock = MockSdvAdb()
    sdv_device.adb.return_value = adb_mock

    # Configure info property
    sdv_device.info = MockSdvInfo()

    # Configure vm property
    sdv_device.vm = dhi_mockers.MockDhi()

    # Configure services
    sdv_device.services.return_value = mock.MagicMock()

    return sdv_device


def MockSdvInfo():
    """A factory that returns a configured MagicMock mimicking an SdvInfo object.

    By default, this mock is configured for Cuttlefish (is_cuttlefish=True,
    is_hardware=False).
    To configure this mock for Hardware, call the attached `set_hw()` method on
    the returned object.

    Pre-populates properties across both Cuttlefish and Hardware architectures
    so that MagicMock does not return objects that cause string-formatting
    errors.
    """
    info = mock.MagicMock()
    info.is_hardware = False
    info.is_cuttlefish = True
    info.instance_number = DEFAULT_MOCK_INSTANCE_NUMBER
    info.instance_name = DEFAULT_MOCK_INSTANCE_NAME

    def set_hw():
        info.is_hardware = True
        info.is_cuttlefish = False
        info.qvm_guest_name = DEFAULT_MOCK_QVM_GUEST_NAME

    def set_cf():
        info.is_hardware = False
        info.is_cuttlefish = True
        info.qvm_guest_name = None

    info.set_hw = set_hw
    info.set_cf = set_cf
    return info
