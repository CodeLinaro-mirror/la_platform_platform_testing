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

"""SDV Oem A/B Updater Reboot E2E Test

Check that Oem A/B Updater state is maintained after reboots.
"""

import sys
from mobly import asserts
import logging
from sdv_test_fw.device.sdv_device import SdvAdb
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvE2EOemAbUpdaterRebootTest(sdv_base_test.SdvBaseTestClass):

  CLEAR_ACTIVE_OEM_SLOT = "setprop persist.sdv.active_oem_slot ''"
  CLEAR_OEM_UPDATE_STATE = "setprop persist.sdv.oem_update_state ''"

  UPDATE_CLIENT_PATH = '/product/bin/sdv_oem_partition_update_client'
  # sdv_oem_partition_update_client commands
  GET_CURRENT_STATE = f'{UPDATE_CLIENT_PATH} get-current-state'
  GET_ACTIVE_SLOT = f'{UPDATE_CLIENT_PATH} get-active-slot'
  GET_CURRENT_SLOT = f'{UPDATE_CLIENT_PATH} get-current-slot'
  PREPARE_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} prepare'
  ACTIVATE_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} activate'
  COMMIT_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} commit'
  ROLLBACK_UPDATE_CLIENT = f'{UPDATE_CLIENT_PATH} rollback'

  # Assertion values
  READY = 'Ready'
  PREPARE = 'Prepare'
  ACTIVE_PRE_REBOOT = 'ActivePreReboot'
  ACTIVE_POST_REBOOT = 'ActivePostReboot'
  ROLLBACK_REBOOT = 'RollbackReboot'

  def setup_class(self):
    super().setup_class()
    self.sdv_device: SdvAdb = self.get_device('device1').adb()

  def setup_test(self):
    self.sdv_device.root_device()
    self.sdv_device.wait_for_device_online()

  def teardown_test(self):
    try:
      current_state = self.get_current_state()
      if current_state in (self.PREPARE, self.ACTIVE_PRE_REBOOT, self.ACTIVE_POST_REBOOT):
        logging.info(f"Teardown: Rolling back state from '{current_state}'")
        self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)
        if current_state == self.ACTIVE_POST_REBOOT:
          self.sdv_device.reboot_device()
    except Exception as e:
      logging.error(f"Teardown: Failed to restore state: {e}")
    finally:
      super().teardown_test()

  def get_current_state(self):
    return self.sdv_device.execute_shell_command(self.GET_CURRENT_STATE).split(
        ': '
    )[1]

  def get_active_slot(self):
    return self.sdv_device.execute_shell_command(self.GET_ACTIVE_SLOT).split(
        ': '
    )[1]

  def get_current_slot(self):
    return self.sdv_device.execute_shell_command(self.GET_CURRENT_SLOT).split(
        ': '
    )[1]

  # Wipe the active_oem_slot and oem_update_state properties, simulating wiping the data partition.
  def fake_data_partition_wipe(self):
    self.sdv_device.execute_shell_command(self.CLEAR_ACTIVE_OEM_SLOT)
    self.sdv_device.execute_shell_command(self.CLEAR_OEM_UPDATE_STATE)

  def test_full_update(self):
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    self.sdv_device.reboot_device()
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())

    self.sdv_device.execute_shell_command(self.COMMIT_UPDATE_CLIENT)
    asserts.assert_equal(self.READY, self.get_current_state())

  def test_prepare_update_commit_and_reboot(self):
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    asserts.assert_equal(self.ACTIVE_PRE_REBOOT, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())

    self.sdv_device.execute_shell_command(self.COMMIT_UPDATE_CLIENT)
    asserts.assert_equal(self.READY, self.get_current_state())

  def test_prepare_update_rollback_and_reboot(self):
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    asserts.assert_equal(self.ACTIVE_PRE_REBOOT, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)
    asserts.assert_equal(self.ROLLBACK_REBOOT, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.READY, self.get_current_state())

  def test_ready_reset_system_properties(self):
    asserts.assert_equal(self.READY, self.get_current_state())
    prev_active_slot = self.get_active_slot()

    self.fake_data_partition_wipe()
    self.sdv_device.reboot_device()

    active_slot = self.get_active_slot()
    # Ensure that the same active slot is maintained after rebooting.
    asserts.assert_equal(prev_active_slot, active_slot)
    # Ensure that the current slot is the same as the active slot.
    asserts.assert_equal(active_slot, self.get_current_slot())
    asserts.assert_equal(self.READY, self.get_current_state())

  def test_prepare_reset_system_properties(self):
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    prev_active_slot = self.get_active_slot()
    self.fake_data_partition_wipe()
    self.sdv_device.reboot_device()

    active_slot = self.get_active_slot()
    asserts.assert_equal(prev_active_slot, active_slot)
    asserts.assert_equal(active_slot, self.get_current_slot())
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    # Reset device to Ready
    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    asserts.assert_equal(self.ACTIVE_PRE_REBOOT, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())

    self.sdv_device.execute_shell_command(self.COMMIT_UPDATE_CLIENT)
    asserts.assert_equal(self.READY, self.get_current_state())

  def test_prepare_update_reset_system_properties(self):
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    asserts.assert_equal(self.ACTIVE_PRE_REBOOT, self.get_current_state())
    prev_active_slot = self.get_active_slot()

    self.fake_data_partition_wipe()
    self.sdv_device.reboot_device()
    # Ensure that the active slot has been flipped and the update state has changed to ActivePostReboot.
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())
    asserts.assert_equal(prev_active_slot, self.get_current_slot())

    prev_active_slot = self.get_active_slot()
    self.fake_data_partition_wipe()
    self.sdv_device.reboot_device()

    active_slot = self.get_active_slot()
    asserts.assert_equal(prev_active_slot, active_slot)
    asserts.assert_equal(active_slot, self.get_current_slot())
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())

    self.sdv_device.execute_shell_command(self.COMMIT_UPDATE_CLIENT)
    asserts.assert_equal(self.READY, self.get_current_state())

    self.fake_data_partition_wipe()
    self.sdv_device.reboot_device()

    active_slot = self.get_active_slot()
    asserts.assert_equal(prev_active_slot, active_slot)
    asserts.assert_equal(active_slot, self.get_current_slot())

    asserts.assert_equal(self.READY, self.get_current_state())

  def test_rollback_reboot_reset_system_properties(self):
    asserts.assert_equal(self.READY, self.get_current_state())

    self.sdv_device.execute_shell_command(self.PREPARE_UPDATE_CLIENT)
    asserts.assert_equal(self.PREPARE, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ACTIVATE_UPDATE_CLIENT)
    asserts.assert_equal(self.ACTIVE_PRE_REBOOT, self.get_current_state())

    self.sdv_device.reboot_device()
    asserts.assert_equal(self.ACTIVE_POST_REBOOT, self.get_current_state())

    self.sdv_device.execute_shell_command(self.ROLLBACK_UPDATE_CLIENT)
    asserts.assert_equal(self.ROLLBACK_REBOOT, self.get_current_state())

    prev_active_slot = self.get_active_slot()
    self.fake_data_partition_wipe()
    self.sdv_device.reboot_device()

    active_slot = self.get_active_slot()
    asserts.assert_equal(prev_active_slot, active_slot)
    asserts.assert_equal(active_slot, self.get_current_slot())
    asserts.assert_equal(self.READY, self.get_current_state())


if __name__ == '__main__':
  index = sys.argv.index('--')
  sys.argv = sys.argv[:1] + sys.argv[index + 1 :]
  sdv_test_runner.run()
