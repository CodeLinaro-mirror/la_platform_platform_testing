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

import logging
import time

from absl.testing import parameterized

from display_safety_test.test_base import display_safety_test_base
from spectatio_host_tf.core import test_runner


class DisplaySafetyClusterLogVerificationTest(
    display_safety_test_base.DisplaySafetyBaseTestClass,
    parameterized.TestCase,
):
  """
    Verifies that commands sent from DriverUI (IVI) are correctly received and processed by HAR.
  """

  _HAR_LOGCAT_GREP_TEXT: str = 'harry-app'

  def setup_class(self):
    self.default_log_level = 'D'
    super().setup_class()

    # Wait to ensure Comms have enough time to connect between VMs
    logging.info(f'{self._LOG_TAG}: Waiting 5 seconds for Comms to connect.')
    time.sleep(5)

    # Set base state: light mode, default theme (8), and toggle variant (50)
    logging.info(f'{self._LOG_TAG}: Setting base state on IVI (device2).')
    self.device2.adb.execute_shell_command('cmd uimode night no')
    self.device2.adb.execute_shell_command('cmd car_service inject-key -d 1 8')
    self.device2.adb.execute_shell_command('cmd car_service inject-key -d 1 50')

    # Wait for the commands to take effect and be processed
    time.sleep(2)

  def setup_test(self):
    super().setup_test()

    # Clear logcat buffer on HAR (device1)
    logging.info(f'{self._LOG_TAG}: Clearing logcat buffer on HAR (device1).')
    self.device1.adb.clear_logcat()

  def _send_command_and_verify_log(self, command: str, expected_log_msg: str):
    """
      Executes a command on DriverUI (device2) and verifies the resulting logcat entry on HAR (device1).
    """
    # Send command to DriverUI.
    logging.info(f'{self._LOG_TAG}: Sending command to IVI (device2): {command}')
    self.device2.adb.execute_shell_command(command)

    # Poll logcat on HAR for the expected log message.
    logging.info(f'{self._LOG_TAG}: Polling HAR (device1) logcat for: {expected_log_msg}')
    is_found = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._HAR_LOGCAT_GREP_TEXT,
        expected_log_msg,
        timeout=15,
        poll_interval=0.2,
    )

    self.asserts.assert_true(
        is_found,
        f'Expected log "{expected_log_msg}" not found in HAR logcat after sending command to IVI',
    )

  @parameterized.named_parameters(
      {
          'testcase_name': 'variant_switch_logs',
          'command': 'cmd car_service inject-key -d 1 50',
          'expected_log_msg': 'Received variant switch',
          'reset_command': '',
      },
      {
          'testcase_name': 'theme_change_logs',
          'command': 'cmd car_service inject-key -d 1 9',
          'expected_log_msg': 'Received updated design tokens',
          'reset_command': '',
      },
      {
          'testcase_name': 'night_mode_logs',
          'command': 'cmd uimode night yes',
          'expected_log_msg': 'Received updated design tokens',
          'reset_command': 'cmd uimode night no',
      },
  )
  def test_cluster_log_verification(
      self, command: str, expected_log_msg: str, reset_command: str
  ):
    """
      Verifies that commands sent from DriverUI (IVI) are correctly received by HAR.
    """
    logging.info(
        f'{self.test_class_name}: Running test: {self.current_test_info.name}')

    self._send_command_and_verify_log(command, expected_log_msg)

    # Reset state if reset command is provided.
    if reset_command:
      logging.info(
          f'{self.test_class_name}#{self.current_test_info.name}: Resetting'
          f' state using command {reset_command}'
      )
      self.device2.adb.execute_shell_command(reset_command)

    logging.info(
        f'{self.test_class_name}: Completed test: {self.current_test_info.name}')

if __name__ == '__main__':
  test_runner.run()