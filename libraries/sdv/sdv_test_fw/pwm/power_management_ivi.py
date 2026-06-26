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

from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_info
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.pwm import power_management


class PowerManagementIvi(power_management.PowerManagement):
    """Power Management implementation for IVI targets."""

    def __init__(
        self,
        dhi: device_host_interaction.DeviceHostInteraction,
        adb: sdv_adb.SdvAdb,
        device_info: sdv_info.SdvInfo,
    ) -> None:
        super().__init__(dhi, adb, device_info)

    @property
    def implementation_info(self) -> str:
        """String with information about the implementation class."""
        return 'PowerManagementIvi'

    # Not implemented methods must raise an error to ensure they are not used.
    # Move methods up once supported.
    def setup(self) -> None:
        """Sets up the required components for power management."""
        # TODO(b/528248737): Support Power Management on IVI.
        self._not_implemented_error('setup')

    def status(self) -> power_management.PWMStatus:
        """Retrieves the current power management status of the device."""
        # TODO(b/528248737): Support Power Management on IVI.
        self._not_implemented_error('status')

    def prepare_to_suspend_to_ram(self) -> None:
        """Prepares the device to suspend to RAM."""
        # TODO(b/505352922): Support suspend and resume from RAM on IVI.
        self._not_implemented_error('prepare_to_suspend_to_ram')

    def prepare_to_suspend_to_disk(self) -> None:
        """Prepares the device to suspend to disk."""
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error('prepare_to_suspend_to_disk')

    def prepare_to_power_off(self) -> None:
        """Prepares the device to power-off."""
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error('prepare_to_power_off')

    def cancel(self) -> None:
        """Cancels any Power Management preparation."""
        # TODO(b/528248265): Support canceling power management preparation.
        self._not_implemented_error('cancel')

    def suspend_to_ram(self) -> None:
        """Suspends the device to RAM."""
        # TODO(b/505352922): Support suspend and resume from RAM on IVI.
        self._not_implemented_error('suspend_to_ram')

    def suspend_to_disk(self) -> None:
        """Suspends the device to disk."""
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error('suspend_to_disk')

    def resume_from_ram(self) -> None:
        """Resumes the device from RAM."""
        # TODO(b/505352922): Support suspend and resume from RAM on IVI.
        self._not_implemented_error('resume_from_ram')

    def resume_from_disk(self) -> None:
        """Resumes the device from disk."""
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error('resume_from_disk')

    def power_off(self) -> None:
        """Powers off the device."""
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error('power_off')

    def power_on(self) -> None:
        """Powers on the device."""
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error('power_on')
