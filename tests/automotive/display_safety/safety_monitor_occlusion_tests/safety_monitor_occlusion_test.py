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

import json
import logging
import time

from absl.testing import parameterized
from display_safety_test.test_base import display_safety_test_base
from mobly import signals
from spectatio_host_tf.core import test_runner


class SafetyMonitorOcclusionTest(
    display_safety_test_base.DisplaySafetyBaseTestClass,
    parameterized.TestCase,
):
  """
    Verifies that the safety monitor detects occlusion using the HAR debug feature.
  """

  _SAFETY_MONITOR_BINARY = 'har_safety_monitor'
  _LOG_TAG = 'har-safety-monitor'

  # Candidate resource paths for data.json across different deployment types
  _DATA_JSON_CANDIDATE_PATHS = (
      '/apex/com.google.sdv.display_safety.har/etc/harry/assets/common/artifacts/display-2/data.json',
      '/data/com.google.sdv.display_safety.har/assets/common/artifacts/display-2/data.json',
      '/product/etc/harry/assets/common/artifacts/display-2/data.json',
  )

  def setup_test(self):
    if self.device_type != self.DeviceType.SDV_MEDIA:
      raise signals.TestSkip(
          f'SafetyMonitorOcclusionTest is only supported on SDV_MEDIA, skipping on {self.device_type}.'
      )
    super().setup_test()
    self.ad = self.device1
    self.ad.adb.execute_shell_command('setprop log.tag.har-safety-monitor DEBUG')
    self.reset_display_safety_ui_to_default_state()
    self._restart_safety_monitor()

  def _restart_safety_monitor(self):
    """Restarts the safety monitor service to ensure a clean state."""
    logging.info('Restarting safety monitor...')
    self.ad.adb.execute_shell_command(f'stop {self._SAFETY_MONITOR_BINARY}')
    self.ad.adb.execute_shell_command(f'start {self._SAFETY_MONITOR_BINARY}')
    time.sleep(2)  # Wait for it to start

    # Verify it is running
    out = self.ad.adb.execute_shell_command(f'pidof {self._SAFETY_MONITOR_BINARY}')
    if not out:
      raise RuntimeError(f'{self._SAFETY_MONITOR_BINARY} is not running.')

    try:
      self.ad.adb.execute_shell_command(
          'sdv_service_bundle stop'
          ' local-vm:com.google.sdv.display_safety.HarryDemoPublisher/instance-1'
      )
      self.ad.adb.execute_shell_command(
          'sdv_service_bundle start'
          ' local-vm:com.google.sdv.display_safety.HarryDemoPublisher/instance-1'
      )
      time.sleep(1)
    except Exception as e:
      logging.warning('Failed to restart HarryDemoPublisher: %s', e)

  def _clear_logcat(self):
    self.ad.adb.execute_shell_command('logcat -c')

  def _search_logcat(self, pattern: str) -> bool:
    """Searches for a pattern in logcat."""
    cmd = f"logcat -d -s {self._LOG_TAG} | grep '{pattern}'"
    try:
      out = self.ad.adb.execute_shell_command(cmd)
      return bool(out and out.strip())
    except Exception:
      return False

  def _find_data_json_path(self) -> str | None:
    """Dynamically resolves the active data.json location on the device."""
    for path in self._DATA_JSON_CANDIDATE_PATHS:
      try:
        out = self.ad.adb.execute_shell_command(f'ls {path}')
        if out and 'No such file' not in out and 'not found' not in out.lower():
          logging.info(f'Found active data.json at: {path}')
          return path
      except Exception as e:
        logging.warning(f'Error probing path {path}: {e}')
        continue
    return None

  def _get_telltale_bounds(self, telltale_name: str):
    """Fetches the bounds (x, y, width, height) of a telltale from data.json."""
    data_json_path = self._find_data_json_path()
    if not data_json_path:
      logging.error(
          f'Could not find data.json across known candidate paths: {self._DATA_JSON_CANDIDATE_PATHS}'
      )
      return None

    try:
      content = self.ad.adb.execute_shell_command(f'cat {data_json_path}')
      if not content or 'No such file' in content:
        logging.error(f'Failed to read data.json from {data_json_path}')
        return None
      data = json.loads(content)
      for element in data.get('static_ui_elements', []):
        if element.get('name') == telltale_name:
          return (
              element['x'],
              element['y'],
              element['width'],
              element['height'],
          )
    except Exception as e:
      logging.error(f'Failed to parse telltale bounds from {data_json_path}: {e}')
      return None

    logging.error(f'Telltale {telltale_name} not found in {data_json_path}')
    return None

  def test_safety_monitor_telltale_occlusion(self):
    """
    Verifies that the safety monitor detects telltale occlusion.
    """
    logging.info('Running test_safety_monitor_telltale_occlusion')

    telltale = 'SEATBELT_DRIVER'
    telltale_log_name = 'telltale/no-seatbelt'

    # Get telltale coordinates
    bounds = self._get_telltale_bounds(telltale_log_name)
    self.asserts.assert_true(bounds, f'Could not find bounds for {telltale_log_name}')
    x, y, w, h = bounds
    center_x = x + w / 2
    center_y = y + h / 2

    # Move buggy to cover the telltale
    logging.info(f'Moving buggy to cover {telltale_log_name} at ({center_x}, {center_y})')
    self.ad.adb.execute_shell_command(f'harry_rpc_client move-buggy -x {int(center_x)} -y {int(center_y)}')

    # Wait for UI to update
    time.sleep(2)

    self._clear_logcat()

    # Enable the telltale
    logging.info(f'Enabling telltale: {telltale}')
    with self.display_safety_client() as client:
      client.post_telltale_status(telltale, is_on=True)

    time.sleep(5)  # Wait for processing and monitoring cycle

    # Verify mismatch error
    mismatch_pattern = f'Telltale Mismatch for .*{telltale_log_name}'
    found = self._search_logcat(mismatch_pattern)

    if not found:
      logging.info('Detailed mismatch pattern search...')
      found = self._search_logcat('Telltale Mismatch') and self._search_logcat(telltale_log_name)

    self.asserts.assert_true(found, 'Safety monitor failed to report telltale mismatch when occluded!')

    # Teardown: Move buggy away
    logging.info('Moving buggy away')
    try:
      self.ad.adb.execute_shell_command('harry_rpc_client move-buggy -x 0 -y 0')
    except Exception as e:
      logging.warning('Failed to reset buggy in teardown: %s', e)


if __name__ == '__main__':
  test_runner.run()
