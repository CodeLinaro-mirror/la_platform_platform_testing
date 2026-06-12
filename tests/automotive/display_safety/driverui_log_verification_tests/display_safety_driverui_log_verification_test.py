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

from display_safety_test.test_base import display_safety_test_base
from spectatio_host_tf.core import test_runner


class DisplaySafetyDriverUILogVerificationTest(
    display_safety_test_base.DisplaySafetyBaseTestClass
):
  """
    Verifies that DriverUI boots up and renders correctly after VM boot by checking logcat.
  """

  # We verify the following log sequence after VM boot:
  # 1. IVI VM booted correctly: sys.boot_completed property is 1.
  # 2. DriverUI launched by car service: "CAR.AM: Launching Activity for fixed mode."
  # 3. DriverUI is visible: "ActivityTaskManager: Displayed com.android.car.driverui/.MainActivity"
  # 4. Component is rendered: "Cluster: MainFrame"
  # 5. DriverUI is ready: "MainActivity: DriverUI MainActivity Ready!"

  _CAR_AM_TAG: str = 'CAR.AM'
  _LAUNCH_LOG_MSG: str = 'Launching Activity for fixed mode'

  _ATM_TAG: str = 'ActivityTaskManager'
  _VISIBLE_LOG_MSG: str = 'Displayed com.android.car.driverui/.MainActivity'

  _CLUSTER_TAG: str = 'Cluster'
  _RENDER_LOG_MSG: str = 'MainFrame, HarVariant'

  _DUI_TAG: str = 'MainActivity'
  _READY_LOG_MSG: str = 'DriverUI MainActivity Ready!'

  def setup_class(self):
    self.default_log_level = 'D'
    super().setup_class()

  def _is_driverui_visible(self) -> bool:
    """Checks if DriverUI MainActivity is currently the top resumed activity."""
    cmd = (
        'dumpsys activity activities | grep -E'
        ' "topResumedActivity=ActivityRecord\\{.*com.android.car.driverui/\\.MainActivity"'
    )
    out = self.device1.adb.execute_shell_command(cmd, raise_exception=False)
    return bool(out and out.strip())

  def _verify_logs(self):
    """Verifies the expected logs are present in logcat."""
    # 1. Verify IVI VM booted correctly
    boot_prop = self.device1.adb.getprop('sys.boot_completed')
    self.asserts.assert_equal(boot_prop.strip(), '1', 'sys.boot_completed is not 1')

    # 2. Verify DriverUI is launched by car service (using 60s timeout for slow boot)
    logging.info(f'{self._LOG_TAG}: Verifying DriverUI launch by CarService.')
    launch_found = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._CAR_AM_TAG,
        self._LAUNCH_LOG_MSG,
        timeout=60,
        poll_interval=2,
    )
    self.asserts.assert_true(
        launch_found,
        f'Expected log "{self._LAUNCH_LOG_MSG}" with tag "{self._CAR_AM_TAG}" not found.'
    )

    # 3. Verify DriverUI is visible (ATM Displayed log)
    logging.info(f'{self._LOG_TAG}: Verifying DriverUI visibility.')
    visible_found = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._ATM_TAG,
        self._VISIBLE_LOG_MSG,
        timeout=20,
        poll_interval=2,
    )
    self.asserts.assert_true(
        visible_found,
        f'Expected log "{self._VISIBLE_LOG_MSG}" with tag "{self._ATM_TAG}" not found.'
    )

    # 4. Verify Component is rendered (Cluster MainFrame log)
    logging.info(f'{self._LOG_TAG}: Verifying DriverUI component rendering.')
    render_found = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._CLUSTER_TAG,
        self._RENDER_LOG_MSG,
        timeout=20,
        poll_interval=2,
    )
    self.asserts.assert_true(
        render_found,
        f'Expected log "{self._RENDER_LOG_MSG}" with tag "{self._CLUSTER_TAG}" not found.'
    )

    # 5. Verify DriverUI is ready (DesignCompose ready log)
    logging.info(f'{self._LOG_TAG}: Verifying DriverUI readiness.')
    ready_found = self.device1.adb.poll_logcat_with_grep_text_and_check_for_expected_result(
        self._DUI_TAG,
        self._READY_LOG_MSG,
        timeout=20,
        poll_interval=2,
    )
    self.asserts.assert_true(
        ready_found,
        f'Expected log "{self._READY_LOG_MSG}" with tag "{self._DUI_TAG}" not found.'
    )

  def test_driverui_boot_logs(self):
    """Verifies the launch and render log sequence of DriverUI after VM boot."""
    logging.info(f'{self.test_class_name}: Running test: {self.current_test_info.name}')

    if self._is_driverui_visible():
      logging.info(
          f'{self._LOG_TAG}: DriverUI is already running and visible. Assuming'
          ' successful boot.'
      )
      return

    logging.info(f'{self._LOG_TAG}: DriverUI not visible yet. Waiting for boot logs.')
    self._verify_logs()
    logging.info(f'{self.test_class_name}: Completed test: {self.current_test_info.name}')



if __name__ == '__main__':
  test_runner.run()
