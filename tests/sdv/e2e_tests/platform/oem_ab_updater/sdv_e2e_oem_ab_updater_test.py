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

"""SDV Oem A/B Updater E2E Test

Verify core Oem A/B Updater flows.

Ensure that a sdv_core_cf VM with custom partitions is running before the test
is started.
"""

import re
import sys
from mobly import asserts
from sdv_test_fw.device.sdv_device import SdvAdb
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner

OEM_AB_PAYLOAD_FILE_PATH = '/oem_ab/test_payload'
OEM_AB_UPDATES_PAYLOAD_FILE_PATH = '/oem_ab_updates/test_payload'


class SdvE2EOemAbUpdaterTest(sdv_base_test.SdvBaseTestClass):

  UPDATE_CLIENT_PATH = '/product/bin/sdv_oem_partition_update_client'
  # Teardown commands
  CLEAR_OEM_AB_PAYLOAD_FILEPATH = f'rm -f {OEM_AB_PAYLOAD_FILE_PATH}'
  RW_OEM_AB_MOUNT = 'mount -o rw,remount /oem_ab'
  RO_OEM_AB_MOUNT = 'mount -o ro,remount /oem_ab'
  # sdv_oem_partition_update_client commands
  PREPARE_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} prepare'
  ACTIVATE_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} activate'
  COMMIT_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} commit'
  ROLLBACK_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} rollback'
  WRITE_UPDATE_PAYLOAD = f'{UPDATE_CLIENT_PATH} write-update-payload'
  READ_UPDATE_PAYLOAD = f'{UPDATE_CLIENT_PATH} read-update-payload'

  def setup_class(self):
    super().setup_class()
    self.sdv_device: SdvAdb = self.get_device('device1').adb()

  def setup_test(self):
    self.sdv_device.root_device()
    self.sdv_device.wait_for_device_online()

  def teardown_test(self):
    # Clean up test files
    self.sdv_device.root_device()
    self.sdv_device.execute_shell_command(self.RW_OEM_AB_MOUNT)
    self.sdv_device.execute_shell_command(self.CLEAR_OEM_AB_PAYLOAD_FILEPATH)
    self.sdv_device.execute_shell_command(self.RO_OEM_AB_MOUNT)
    super().teardown_test()

  def assert_read_only(self, file, error_message):
    try:
      self.sdv_device.execute_shell_command(
          f'{self.WRITE_UPDATE_PAYLOAD} null {file}'
      )
    except Exception as e:
      error_output = re.search(r'stderr=\[(.*?)\]', str(e), re.DOTALL).group(1)
      asserts.assert_in(error_message, error_output)
    else:
      asserts.fail(f'Expected {error_message} error, but command succeeded.')

  def assert_partitions_read_only(self):
    self.assert_read_only('/oem_ab_updates/test.txt', 'Read-only file system')
    self.assert_read_only('/oem_ab/test.txt', 'Read-only file system')

  def assert_full_update(self, payload_data):
    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} {payload_data}'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    self.sdv_device.reboot_device_and_verify_logcat()
    self.sdv_device.execute_shell_command(self.COMMIT_UPDATE_CLIENT)
    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_PAYLOAD_FILE_PATH}'
    )

    asserts.assert_in(payload_data, payload_output)

  def test_oem_dir_contents_update(self):
    payload_data = 'test-payload-data'
    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} {payload_data}'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    self.sdv_device.reboot_device_and_verify_logcat()

    # Ensure that the /oem_ab_updates path has been unmounted after a successful activation.
    self.assert_partitions_read_only()

    self.sdv_device.execute_shell_command(self.COMMIT_UPDATE_CLIENT)
    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_PAYLOAD_FILE_PATH}'
    )

    asserts.assert_in(payload_data, payload_output)
    self.assert_partitions_read_only()

  def test_oem_dir_contents_after_two_updates(self):
    self.assert_full_update('update1')
    self.assert_full_update('update2')

  def test_oem_dir_contents_after_rollback(self):
    payload_data = 'update1'
    self.assert_full_update(payload_data)

    # Rollback to Update 1
    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} update2'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    self.sdv_device.reboot_device_and_verify_logcat()
    self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)
    # Ensure that after a rollback the /oem_ab_updates and /oem path is not writable while awaiting a reboot.
    self.assert_partitions_read_only()
    self.sdv_device.reboot_device_and_verify_logcat()

    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_PAYLOAD_FILE_PATH}'
    )
    asserts.assert_in(payload_data, payload_output)

  def test_prepare_rollback(self):
    payload_data = 'test-data'
    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} {payload_data}'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    asserts.assert_in(payload_data, payload_output)

    self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)

    # Ensure that after a rollback the /oem_ab_updates and /oem path is not writable.
    self.assert_partitions_read_only()

  def test_prepare_rollback_reboot(self):
    payload_data = 'test-correct-slot'
    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} {payload_data}'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )

    asserts.assert_in(payload_data, payload_output)

    # Ensure that the correct data is present on the /oem_ab_updates after a reboot.
    self.sdv_device.reboot_device_and_verify_logcat()

    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    asserts.assert_in(payload_data, payload_output)

    # Ensure that the /oem_ab_updates path is still writable.
    payload_data_2 = 'test-correct-slot-2'
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} {payload_data_2}'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )

    asserts.assert_in(payload_data_2, payload_output)

    self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)

  def test_activate_rollback(self):
    payload_data = 'test-data'
    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    self.sdv_device.execute_shell_command(
        f'{self.WRITE_UPDATE_PAYLOAD} {payload_data}'
        f' {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )
    payload_output = self.sdv_device.execute_shell_command(
        f'{self.READ_UPDATE_PAYLOAD} {OEM_AB_UPDATES_PAYLOAD_FILE_PATH}'
    )

    asserts.assert_in(payload_data, payload_output)

    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)

    # Ensure that after activation the /oem_ab_updates and /oem_ab path is not writable.
    self.assert_partitions_read_only()

    self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)

    # Ensure that after a rollback the /oem_ab_updates and /oem_ab path is not writable.
    self.assert_partitions_read_only()

  def test_assert_partitions_read_only(self):
    self.assert_partitions_read_only()


if __name__ == '__main__':
  index = sys.argv.index('--')
  sys.argv = sys.argv[:1] + sys.argv[index + 1 :]
  sdv_test_runner.run()
