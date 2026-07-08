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

    # --------------------------------------------------------------------------
    # Base Overrides
    # --------------------------------------------------------------------------

    def cancel(self) -> None:
        # TODO(b/528248265): Support canceling power management preparation.
        self._not_implemented_error('cancel')

    # --------------------------------------------------------------------------
    # Suspend / Resume RAM
    # --------------------------------------------------------------------------

    def prepare_to_suspend_to_ram(self) -> None:
        # TODO(b/505352922): Support suspend and resume from RAM on IVI.
        self._not_implemented_error('prepare_to_suspend_to_ram')

    def _commit_suspend_to_ram(self) -> None:
        # TODO(b/505352922): Support suspend and resume from RAM on IVI.
        self._not_implemented_error('_commit_suspend_to_ram')

    def _finalize_resume_from_ram(self) -> None:
        # TODO(b/505352922): Support suspend and resume from RAM on IVI.
        self._not_implemented_error('_finalize_resume_from_ram')

    # --------------------------------------------------------------------------
    # Suspend / Resume Disk
    # --------------------------------------------------------------------------

    def prepare_to_suspend_to_disk(self) -> None:
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error('prepare_to_suspend_to_disk')

    def _commit_suspend_to_disk(self) -> None:
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error('_commit_suspend_to_disk')

    def _finalize_resume_from_disk(self) -> None:
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error('_finalize_resume_from_disk')

    # --------------------------------------------------------------------------
    # Power Off / On
    # --------------------------------------------------------------------------

    def prepare_to_power_off(self) -> None:
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error('prepare_to_power_off')

    def _commit_power_off(self) -> None:
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error('_commit_power_off')

    def _finalize_power_on(self) -> None:
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error('_finalize_power_on')
