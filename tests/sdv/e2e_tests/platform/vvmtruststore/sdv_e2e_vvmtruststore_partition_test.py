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

"""E2E test for vvmtruststore partition."""

from mobly import asserts
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner

class SdvE2EVVMTrustStorePartitionTest(sdv_base_test.SdvBaseTestClass):

  def setup_class(self):
    super().setup_class()
    self.sdv_device1 = self.get_device("device1").adb()

  def test_vvmtruststore_block_devices_are_available(self):
    """Verify that the vvmtruststore block devices are available in /dev/block/by-name/."""

    # List all named block devices (which are actually symbolic links to real devices) then filter
    # for vvmtruststore entries.
    vvmtruststore_block_devices_list = self.sdv_device1.execute_shell_command(
        "ls -l /dev/block/by-name/ | grep vvmtruststore"
    )

    # The expected substrings containing symbolic links within an ls output.
    expected_vvmtruststore_link_entries = [
      "vvmtruststore -> /dev/block/",
      "vvmtruststore_preprovisioned_1 -> /dev/block/",
      "vvmtruststore_preprovisioned_2 -> /dev/block/",
      "vvmtruststore_preprovisioned_3 -> /dev/block/",
    ]

    for entry in expected_vvmtruststore_link_entries:
      asserts.assert_in(
        entry,
        vvmtruststore_block_devices_list,
        f"Expected vvmtruststore entry '{entry}' not found in /dev/block/by-name/"
      )

if __name__ == "__main__":
  # Start Test Execution Using SDV Test Framework ( STF )
  sdv_test_runner.run()
