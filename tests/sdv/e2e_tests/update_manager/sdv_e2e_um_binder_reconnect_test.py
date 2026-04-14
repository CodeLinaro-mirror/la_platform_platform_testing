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

"""
SDV Update Manager Agent Binder Reconnect Test

Check that binder services reconnect after the service is killed.
"""

from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner
from sdv_test_fw.update.update_manager_base_class import UpdateManagerBaseClass


class SdvE2EUMBinderReconnectTest(
    sdv_base_test.SdvBaseTestClass, UpdateManagerBaseClass
):
    APEX_NAME = "com.android.sdv.sample.apex.provider"

    def setup_class(self):
        super().setup_class()
        self.init_update_manager_base_class(self.APEX_NAME)
        self.sdv_device.adb().root_device()
        self.upload_system_update_payload()

    def test_boot_control_service_binder_reconnect(self):
        self.stop_service("vendor.boot-default")
        try:
            self.prepare_system_update()
            self.assert_true(False, "Prepare request did not fail")
        except Exception as e:
            e_str = str(e)
            self.assert_in("code: Unavailable", e_str)
            self.assert_in("IBootControl service unavailable", e_str)

        self.start_service("vendor.boot-default")
        self.prepare_system_update()
        self.assert_in_status("PREPARE_COMPLETE")
        self.client.rollback()
        self.assert_in_status("READY")


if __name__ == "__main__":
    # Start Test Execution Using SDV Test Framework ( STF )
    sdv_test_runner.run()
