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

"""SDV ADB Remount Test

Verifies that adb remount makes /system writable and changes persists across reboots.
"""

from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner

TEST_FILE = "/system/bin/remount_smoke_test"


class SdvE2EAdbRemountTest(sdv_base_test.SdvBaseTestClass):

    def setup_class(self):
        super().setup_class()
        self.sdv_device = self.get_device('device1')

    def teardown_class(self):
        self.sdv_device.adb().remount_device()
        self.sdv_device.adb().execute_shell_command(f"rm -f {TEST_FILE}")
        super().teardown_class()

    def test_adb_remount(self):
        # Perform remount
        self.sdv_device.adb().remount_device()

        # Reboot to apply changes
        self.sdv_device.adb().reboot_device()
        self.sdv_device.adb().wait_for_boot_complete()

        # Run remount again to make /system RW post-reboot
        self.sdv_device.adb().remount_device()

        # Verify that /system is now writable
        test_content = "SDV_REMOUNT_OK"
        self.sdv_device.adb().execute_shell_command(f"echo {test_content} > {TEST_FILE}")
        read_content = self.sdv_device.adb().execute_shell_command(f"cat {TEST_FILE}")
        asserts.assert_equal(test_content, read_content, "Initial write to /system failed!")

        # Verify that writes persist after reboot
        self.sdv_device.adb().reboot_device()
        self.sdv_device.adb().wait_for_boot_complete()
        read_content_after = self.sdv_device.adb().execute_shell_command(f"cat {TEST_FILE}")
        asserts.assert_equal(test_content, read_content_after, "Content did NOT persist after reboot!")

if __name__ == '__main__':
    sdv_test_runner.run()
