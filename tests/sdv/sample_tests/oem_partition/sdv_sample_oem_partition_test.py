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

"""SDV OEM Partition Sample Test

Tests mounting of additional OEM partitions as required for A/B updates.
"""

from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvSampleOemPartitionTest(sdv_base_test.SdvBaseTestClass):

    OEM_PARTITION_MOUNT_POINT = "/oem_ab"
    EXPECTED_OEM_PARTITION_DEVICE_REGEX = rf"/dev/block/vd\w+\d? on {OEM_PARTITION_MOUNT_POINT} type f2fs \(.*lookup_mode=perf\)"
    EXPECTED_OEM_PARTITION_CONTENT_1 = "/oem_ab/hello_oem.txt"
    EXPECTED_OEM_PARTITION_FILE_CONTENT_1 = "SDV OEM partition test!"

    OEM_METADATA_PARTITION_MOUNT_POINT = "/oem_ab_metadata"
    EXPECTED_OEM_METADATA_PARTITION_DEVICE_REGEX = rf"/dev/block/vd\w+\d? on {OEM_METADATA_PARTITION_MOUNT_POINT} type ext4 \(rw.*\)"

    # Retrieve the devices dynamically using the system props
    DEVICE_A_SYS_PROP = "ro.boot.sdv.oem_slot_a_device"
    DEVICE_B_SYS_PROP = "ro.boot.sdv.oem_slot_b_device"

    def setup_class(self):
        super().setup_class()
        self.device1 = self.get_device('device1').adb()
        self.device1_device_a = self.device1.getprop(self.DEVICE_A_SYS_PROP)
        self.device1_device_b = self.device1.getprop(self.DEVICE_B_SYS_PROP)

    def setup_test(self):
        self.device1.root_device()
        super().setup_test()

    def test_block_devices_exist(self):
        """Verify that all expected block devices exist"""
        for dev in (self.device1_device_a, self.device1_device_b):
            ls_output = self.device1.execute_shell_command(f"ls {dev}").strip()
            asserts.assert_equal(ls_output, dev, f"Block device {dev} not found")

    def test_oem_partition_is_mounted(self):
        """Verify that /oem_ab is mounted"""

        mount_output = self.device1.execute_shell_command(f"mount")
        asserts.assert_regex(mount_output, self.EXPECTED_OEM_PARTITION_DEVICE_REGEX, f"Failed to find mount info for '{self.OEM_PARTITION_MOUNT_POINT}'")

    def test_oem_metadata_partition_is_mounted(self):
        """Verify that /oem_ab_metadata is mounted"""

        mount_output = self.device1.execute_shell_command(f"mount")
        asserts.assert_regex(mount_output, self.EXPECTED_OEM_METADATA_PARTITION_DEVICE_REGEX, f"Failed to find mount info for '{self.OEM_METADATA_PARTITION_MOUNT_POINT}'")

    def test_oem_partition_content(self):
        """Verify that the /oem_ab directory contains the expected files"""
        ls_output = self.device1.execute_shell_command(f"ls -l {self.OEM_PARTITION_MOUNT_POINT}/*")
        asserts.assert_in(self.EXPECTED_OEM_PARTITION_CONTENT_1, ls_output, f"File {self.EXPECTED_OEM_PARTITION_CONTENT_1} not found in OEM partition")

        file_content = self.device1.execute_shell_command(f"cat {self.EXPECTED_OEM_PARTITION_CONTENT_1}")
        asserts.assert_equal(file_content, self.EXPECTED_OEM_PARTITION_FILE_CONTENT_1)


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework ( STF )
    sdv_test_runner.run()
