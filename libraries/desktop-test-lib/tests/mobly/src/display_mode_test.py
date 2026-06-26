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

import logging
import unittest
from typing import Any, Dict, List

from desktop_test_lib.mobly.desktop_test_base import DesktopTestBase, TestOption

_LOG = logging.getLogger(__name__)


class DisplayModeSelectionTest(DesktopTestBase, unittest.TestCase):
    """Integration test for mode downgrade and hotplug that covers DisplayManager and SurfaceFlinger
    using VKMS. We need a host-side test wrapper since VKMS setup triggers soft device reboot.
    """

    def __init__(self, configs: Dict[str, Any]) -> None:
        super().__init__(configs)
        self.set_apk_info(
            apk_name='DesktopTestLibTests',
            package='platform.test.desktop.tests'
        )

    def test_hotplug_preserves_user_preferred_display_mode_single_display(self):
        self.run_instrumentation_test(
            'platform.test.desktop.DisplayModeHotplugTest#testSetUserPreferredDisplayMode_persistsAcrossHotplug'
        )

    def test_hotplug_preserves_user_preferred_display_mode_multiple_displays(self):
        self.run_instrumentation_test(
            'platform.test.desktop.DisplayModeHotplugTest#testSetUserPreferredDisplayMode_multipleDisplaysPersistsAcrossHotplug'
        )

    def test_display_mode_downgrade(self):
        self.run_instrumentation_test(
            'platform.test.desktop.DisplayModeDowngradeTest#testSetUserPreferredDisplayMode_downgradesWhenRejected'
        )

    def run_instrumentation_test(self,
            test_name: str,
            options: List[TestOption] = []) -> Dict[str, Any]:
        result = super().run_instrumentation_test(
            test_name,
            options + [self.user_params.get("run_type", TestOption.ENABLE_AUTOMATED)]
        )
        self.assert_overall_result()
        return result
