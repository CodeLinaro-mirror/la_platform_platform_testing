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

  _HAR_LOGCAT_GREP_TEXT: str = 'har'
  _DUI_LOGCAT_GREP_TEXT: str = 'MainActivity'
  _DUI_READY_LOG_MSG: str = 'DriverUI MainActivity Ready!'
  _HAR_READY_LOG_MSG: str = 'HAR Ready'
  _READINESS_TIMEOUT_SECS: int = 60

  _DEVICE_PROCESS_MAPPING: dict[str, tuple[str, str]] = {
      'device2': ('com.android.car.driverui', 'IVI (device2)'),
      'device1': ('harry', 'HAR (device1)'),
  }

  def setup_class(self):
    self.default_log_level = 'D'
    super().setup_class()

    # Kill and restart processes to ensure fresh readiness logs
    logging.info(f'{self._LOG_TAG}: Restarting HAR and DriverUI to get fresh logs.')
    self._restart_services()

    # Wait for readiness instead of hard sleep
    logging.info(f'{self._LOG_TAG}: Waiting for Comms readiness.')
    self._wait_for_readiness()

    # Set base state: light mode, default theme (8), and toggle variant (50)
    logging.info(f'{self._LOG_TAG}: Setting base state on IVI (device2).')
    self.device2.adb.execute_shell_command('cmd uimode night no')
    # Key event 8 sets the default theme
    self.device2.adb.execute_shell_command('cmd car_service inject-key -d 1 8')
    self.device2.adb.execute_shell_command('am broadcast -a com.android.car.driverui.SET_VARIANT --es variant Modern', raise_exception=False)

    # Wait for the commands to take effect and be processed
    time.sleep(2)

  def _restart_services(self):
    """Reboots HAR and restarts DriverUI process."""
    # Kill DriverUI to ensure a clean start
    logging.info(f'{self._LOG_TAG}: Killing DriverUI process.')
    self.device2.adb.execute_shell_command('am force-stop com.android.car.driverui', raise_exception=False)

    # Reboot HAR device with retry logic
    max_attempts = 3
    for attempt in range(1, max_attempts + 1):
      logging.info(f'{self._LOG_TAG}: Rebooting HAR device (attempt {attempt}/{max_attempts}).')
      try:
        self.device1.adb.execute_shell_command('reboot', raise_exception=False)

        # Wait for device to go offline
        start_time = time.time()
        went_offline = False
        while time.time() - start_time < 15:
          try:
            self.device1.adb.getprop('ro.build.id')
            time.sleep(1)
          except Exception:
            went_offline = True
            break

        if not went_offline:
          raise Exception("Device failed to go offline after reboot command")

        # Wait for device to come online
        start_time = time.time()
        is_online = False
        while time.time() - start_time < 60:
          try:
            boot_completed = self.device1.adb.getprop('sys.boot_completed')
            if boot_completed and boot_completed.strip() == '1':
              is_online = True
              break
          except Exception:
            pass
          time.sleep(2)

        if is_online:
          logging.info(f'{self._LOG_TAG}: HAR device is back online.')
          break
        else:
          logging.warning(f'{self._LOG_TAG}: HAR device failed to come online after 60s on attempt {attempt}.')
          if attempt == max_attempts:
            raise Exception("HAR device failed to come online after max attempts")
      except Exception as e:
        logging.warning(f'{self._LOG_TAG}: Error during reboot attempt {attempt}: {e}')
        if attempt == max_attempts:
          raise e

    # Wait a bit after boot for services to settle
    time.sleep(5)

    # TODO(b/540796663): Remove test-side re-rooting once device preparer XML handles restoring root after reboot.
    # Ensure adb root after reboot so sdv_service_bundle can bind to ILifecycleManager without aborting (ret: 134)
    logging.info(f'{self._LOG_TAG}: Re-establishing adb root on HAR device after reboot.')
    self.device1.adb.root()

    # Start DriverUI
    logging.info(f'{self._LOG_TAG}: Starting DriverUI process.')
    self.device2.adb.execute_shell_command('am start --user 0 -n com.android.car.driverui/.MainActivity', raise_exception=False)

  def _wait_for_readiness(self):
    """Polls both DUI and HAR for readiness logs."""
    # HAR (device1)
    logging.info(f'{self._LOG_TAG}: Polling HAR (device1) for readiness log.')
    har_ready = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._HAR_LOGCAT_GREP_TEXT,
        self._HAR_READY_LOG_MSG,
        timeout=self._READINESS_TIMEOUT_SECS,
        poll_interval=1,
    )
    if not har_ready:
      self.asserts.abort_class('HAR failed to signal readiness log.')

    # DriverUI (device2)
    logging.info(f'{self._LOG_TAG}: Polling IVI (device2) for readiness log.')
    dui_ready = self.device2.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._DUI_LOGCAT_GREP_TEXT,
        self._DUI_READY_LOG_MSG,
        timeout=self._READINESS_TIMEOUT_SECS,
        poll_interval=1,
    )
    if not dui_ready:
      self.asserts.abort_class('DriverUI failed to signal readiness log.')

  def _verify_process_running(self, device, process_name: str, device_name: str):
    """Verifies that a process is active and running on the given device."""
    logging.info(f'{self._LOG_TAG}: Verifying process "{process_name}" is running on {device_name}.')
    pid = device.adb.execute_shell_command(f'pidof {process_name}', raise_exception=False)
    if not pid:
      self.asserts.abort_class(
          f'Pre-flight check failed: Process "{process_name}" is not running on {device_name}.'
      )

  def setup_test(self):
    super().setup_test()

    # Clear logcat buffer on HAR (device1)
    logging.info(f'{self._LOG_TAG}: Clearing logcat buffer on HAR (device1).')
    self.device1.adb.clear_logcat()

    # Pre-flight checks to ensure critical processes are alive before running tests.
    for attr_name, (process_name, device_name) in self._DEVICE_PROCESS_MAPPING.items():
      device = getattr(self, attr_name)
      self._verify_process_running(device, process_name, device_name)

  def _send_command_and_verify_log(self, command: str, expected_log_msg: str):
    """
      Executes a command on DriverUI (device2) and verifies the resulting logcat entry on HAR (device1).
    """
    # Send command to DriverUI and verify no error was returned.
    logging.info(f'{self._LOG_TAG}: Sending command to IVI (device2): {command}')
    cmd_output = self.device2.adb.execute_shell_command(command)
    if 'Error' in cmd_output or 'Exception' in cmd_output or 'not found' in cmd_output:
      self.asserts.fail(f'Command "{command}" failed on IVI with unexpected output: {cmd_output}')

    # Poll logcat on HAR for the expected log message.
    logging.info(f'{self._LOG_TAG}: Polling HAR (device1) logcat for: {expected_log_msg}')
    is_found = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._HAR_LOGCAT_GREP_TEXT,
        expected_log_msg,
        timeout=30,
        poll_interval=0.2,
    )

    if not is_found:
      recent_logs = self.device1.adb.grep_from_logcat(self._HAR_LOGCAT_GREP_TEXT)
      self.asserts.fail(
          f'Expected log "{expected_log_msg}" not found in HAR logcat after sending command "{command}" to IVI. '
          f'Recent logs for "{self._HAR_LOGCAT_GREP_TEXT}":\n{recent_logs}'
      )

  @parameterized.named_parameters(
      {
          'testcase_name': 'variant_switch_logs',
          'command': 'am broadcast -a com.android.car.driverui.SET_VARIANT --es variant Retro',
          'expected_log_msg': 'Received variant switch',
          'reset_command': '',
      },
      {
          'testcase_name': 'theme_change_logs',
          'command': 'am broadcast -a com.android.car.driverui.SIMULATE_KEY --ei keyCode 9',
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

    try:
      self._send_command_and_verify_log(command, expected_log_msg)
    finally:
      # Guarantee state reset if reset command is provided.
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
