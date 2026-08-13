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

import enum
import logging

from mobly import signals
from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_property

DEVICE_TAG_PREFIX = 'device'

# Supported QVM Guest Names
QVM_CORE_1 = 'sdv-1'
QVM_CORE_2 = 'sdv-2'


def build_device_tag(device_id: int) -> str:
    """Builds a standardized device tag string based on the device ID.

    Args:
        device_id: The integer identifier of the device.

    Returns:
        The formatted device tag string (e.g., 'device1').
    """
    return f'{DEVICE_TAG_PREFIX}{device_id}'


class SdvDeviceInfoError(signals.ControllerError):
    """Raised when there is an issue reading or parsing SDV device information."""

    pass


class SdvTarget(enum.Enum):
    CORE = 'core'
    MEDIA = 'media'
    # IVI targets. Legacy ivi is kept for backwards compatibility.
    AUTO_SDV = 'auto_sdv'
    IVI = 'ivi'

    @classmethod
    def from_flavor(cls, device_flavor: str) -> 'SdvTarget':
        # The flavor property contains information about the target.
        # SdvTarget values must match with the targets in the property.
        for target in cls:
            if target.value in device_flavor:
                return target

        raise SdvDeviceInfoError(f'Device target not found in {device_flavor}')


class SdvVm(enum.Enum):
    CF = 'CF VM'
    HW = 'HW VM'

    @classmethod
    def from_hw_lab(cls, hw_lab_prop: str) -> 'SdvVm':
        # If ro.boot.sdv.hw_lab is 'true', it is hardware.
        # Otherwise (absent, empty, 'false'), it defaults to Cuttlefish (CF).
        if hw_lab_prop == 'true':
            return cls.HW
        return cls.CF


class SdvInfo:
    """Stores relevant Instance information for SDV testing.

    The information that does not change throughout the test life cycle is kept
    for easy access, as it is accurate and efficient.

    This information is available even if the device is offline, which is
    critical when accessing the system properties via adb is not possible.
    """

    INSTANCE_NAME_PREFIX = 'instance'

    def __init__(self, adb_device: sdv_adb.SdvAdb):
        """Initialize with all relevant device information for SDV.

        Args:
            adb_device: SdvAdb for interacting with the device.
        """

        self.instance_name = adb_device.prop.get(
            sdv_property.SdvDeviceProperty.INSTANCE_NAME
        )

        self.serial = adb_device.get_device_serial()

        # The target and VM architecture can be inferred from the flavor of the device.
        device_flavor = adb_device.prop.get(
            sdv_property.SdvDeviceProperty.BUILD_FLAVOR
        )
        self._target = SdvTarget.from_flavor(device_flavor)

        # Retrieve hw_lab property to determine the VM architecture
        hw_lab = adb_device.prop.get(sdv_property.SdvDeviceProperty.HW_LAB)
        self._vm = SdvVm.from_hw_lab(hw_lab)

    @property
    def device_tag(self) -> str:
        """Returns the device tag identifier for the device.

        Typically follows the format 'device<number>' (e.g., 'device1').
        Provides
        special mapping for secondary VMs in hardware setups to align with
        expectations.
        """
        # In HW, only 2VMs is supported for multiVM tests. There is a temporary
        # workaround in the setup that requires the instance name for the second
        # VM to be instance3. TODO(458268779): Remove conditional when bug is
        # fixed and setup is aligned between CF and HW.
        if self.is_hardware:
            if self.instance_number > 1:
                return build_device_tag(device_id=2)

        return build_device_tag(self.instance_number)

    @property
    def default_local_config_name(self) -> str:
        """Returns the default local configuration name for the device.

        Returns:
            The formatted config name string (e.g., 'sdv_core_instance1',
            `sdv_core_instance2`, `sdv_ivi_instance1`, etc).
        """
        # The config file for both IVI and AUTO_SDV targets keeps the IVI naming.
        target_value = (
            SdvTarget.IVI.value if self.is_ivi else self._target.value
        )
        return f'sdv_{target_value}_{self.instance_name}'

    @property
    def instance_number(self) -> int:
        """Returns the instance number derived from the instance name.

        Returns:
          int: Instance number (i.e. 1, 2, 3)
        """
        if not self.instance_name.startswith(self.INSTANCE_NAME_PREFIX):
            logging.error(
                'Not possible to parse instance number. Unexpected instance'
                f' name {self.instance_name}. Expected format:'
                f' {self.INSTANCE_NAME_PREFIX}<number>'
            )
            raise SdvDeviceInfoError(
                f'Invalid instance name format: {self.instance_name}. Expected'
                f' format: {self.INSTANCE_NAME_PREFIX}<number>'
            )
        return int(self.instance_name[len(self.INSTANCE_NAME_PREFIX) :])

    @property
    def ip(self) -> str:
        """Returns the IP address of the device.

        Returns:
          str: The IP address extracted from the device serial.
        """
        return self.serial.split(':')[0]

    @property
    def port(self) -> str:
        """Returns the port of the device.

        Returns:
          str: The port extracted from the device serial.
        """
        return self.serial.split(':')[1]

    @property
    def is_cuttlefish(self) -> bool:
        """Checks if the current device is a Cuttlefish (CF) virtual device.

        Returns:
          bool: True if the device is identified as CF, False otherwise.
        """
        return self._vm is SdvVm.CF

    @property
    def is_hardware(self) -> bool:
        """Checks if the current device is a Hardware VM.

        Returns:
          bool: True if the device is identified as HW, False otherwise.
        """
        return self._vm is SdvVm.HW

    @property
    def is_core(self) -> bool:
        """Checks if the target of the device is SDV Core.

        Returns:
          bool: True if the device is identified as SDV Core target, False
          otherwise.
        """
        return self._target is SdvTarget.CORE

    @property
    def is_ivi(self) -> bool:
        """Checks if the target of the device is IVI.

        We consider both the original target name and the one after the
        consolidation of the targets.

        Returns:
          bool: True if the device is identified as IVI, False otherwise.
        """
        return self._target in (SdvTarget.IVI, SdvTarget.AUTO_SDV)

    @property
    def is_media(self) -> bool:
        """Checks if the target of the device is Media.

        Returns:
          bool: True if the device is identified as media, False otherwise.
        """
        return self._target is SdvTarget.MEDIA

    @property
    def is_sdv(self) -> bool:
        """Checks if the target is SDV.

        Both core and media targets are considered SDV.

        Returns:
          bool: True if the device is identified as SDV, False otherwise.
        """
        return self.is_core or self.is_media

    @property
    def qvm_guest_name(self) -> str:
        """Returns the QVM guest name (e.g., 'sdv-1') based on the device info.

        Relevant only for HW. Supported only for CORE devices.

        Returns:
            str: The QVM guest name.

        Raises:
            SdvDeviceInfoError: If the device target is not supported.
        """
        if not self.is_hardware:
            raise SdvDeviceInfoError('QVM guest name is only relevant for HW')

        if not self.is_core:
            raise SdvDeviceInfoError(
                f'QVM guest name is not yet supported for: {self._target.value}'
            )

        # Framework setup ensures a static mapping:
        #   device1 -> instance1 (sdv-1)
        #   device2 -> instance3 (sdv-2)
        # Extract the numeric part from the device tag (e.g., 'device1' -> '1')
        device_num = self.device_tag.replace(DEVICE_TAG_PREFIX, '')
        return f'sdv-{device_num}'
