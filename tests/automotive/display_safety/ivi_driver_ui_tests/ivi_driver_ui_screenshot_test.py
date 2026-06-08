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
from typing import Dict

from display_safety_utils import screenshot_util
from display_safety_test.test_base import display_safety_test_base
from spectatio_host_tf.core import test_runner
from spectatio_host_tf.utils import error_handler


class IVIDriverUIScreenshotTest(display_safety_test_base.DisplaySafetyBaseTestClass):
  """
    Display Safety IVI Screenshot Test: Compares the screenshot of IVI display
    with the golden image.

    Default Golden Images are added as resources. Each test case has a default
    golden image with the test name as the filename in the resources.

    If Custom Golden Images are required, they can be passed as test arguments
    using --test_args=<test_name>_golden_image_path='/path/to/golden/image.jpg'
  """

  _LOG_TAG = 'IVIDriverUIScreenshotTest'

  _DEVICE_TYPE_TO_SCREENSHOT_STRATEGY: Dict[display_safety_test_base.DisplaySafetyBaseTestClass.DeviceType, str] = {
      display_safety_test_base.DisplaySafetyBaseTestClass.DeviceType.SDV_MEDIA: screenshot_util.DisplaySafetyScreenshotUtil.DisplaySafetyScreenshotStrategy.HAR_DISPLAY_SCREENSHOT_USING_ADB.value,
      display_safety_test_base.DisplaySafetyBaseTestClass.DeviceType.SDV_IVI: screenshot_util.DisplaySafetyScreenshotUtil.DisplaySafetyScreenshotStrategy.IVI_DISPLAY_SCREENSHOT_USING_ADB.value,
  }

  def take_device_screenshot(self, screenshot_path: str):
    """
      Takes a screenshot based on the detected device type.
    """
    screenshot_strategy = self._DEVICE_TYPE_TO_SCREENSHOT_STRATEGY.get(self.device_type)
    if screenshot_strategy:
      self.screenshot.take_screenshot(
          screenshot_strategy,
          device=self.device1,
          screenshot_path=screenshot_path,
          display_id=1,
      )
    else:
      raise error_handler.SpectatioFrameworkError(
          f'Unsupported device type "{self.device_type}". Cannot take screenshot.'
      )

  def setup_test(self):
    """
      Prepares paths for the test.
    """
    super().setup_test()
    try:
      self.golden_image_path = self.get_golden_image_path(
          test_name=self.current_test_info.name,
          pkg_name='ivi_driver_ui_test_resources',
      )
    except FileNotFoundError:
      self.golden_image_path = None

    self.test_image_path = self.get_output_path_for_image(
        f'{self.current_test_info.name}_test_image.jpg'
    )
    self.diff_image_path = self.get_output_path_for_image(
        f'{self.current_test_info.name}_diff_image.jpg'
    )

  def _set_night_mode(self, enabled: bool):
    mode = 'yes' if enabled else 'no'
    cmd = f'cmd uimode night {mode}'
    logging.info(f'Executing command on IVI: {cmd}')
    self.device1.adb.execute_shell_command(cmd)
    time.sleep(2) # Wait for effect

  def test_driver_ui_visible(self):
    """
      Takes a screenshot of the IVI display and compares it against a
      golden image to ensure DriverUI is visible.
    """
    logging.info(
        f'{self.test_class_name}: Running test: {self.current_test_info.name}')

    # Set light mode to ensure consistent theme for screenshots.
    self._set_night_mode(False)

    # Wait for the UI to be ready.
    time.sleep(5)

    logging.info(
        f'{self.test_class_name}#{self.current_test_info.name}: Taking'
        ' screenshot of IVI display.'
    )

    # Assuming device1 is the IVI VM
    self.take_device_screenshot(self.test_image_path)

    import cv2
    import numpy as np
    test_img = cv2.imread(self.test_image_path)
    if test_img is not None and len(np.unique(test_img)) <= 2:
        self.asserts.fail(
            'Device screenshot is a solid color or blank, UI did not render correctly.'
        )

    logging.info(
        f'{self.test_class_name}#{self.current_test_info.name}: Comparing'
        ' screenshot with golden image.'
    )

    are_images_similar = self.compare_images(
        self.golden_image_path, self.test_image_path, self.diff_image_path
    )

    self.asserts.assert_true(
        are_images_similar,
        'Device screenshot does not match the golden image. '
        f'Diff found at: {self.diff_image_path}',
    )

    logging.info(
        f'{self.test_class_name}: Completed test: {self.current_test_info.name}'
    )

  def test_no_media_card_visible(self):
    """
      Takes a screenshot of the IVI display and verifies the presence of the No Media card.
    """
    logging.info(
        f'{self.test_class_name}: Running test: {self.current_test_info.name}')

    # Set light mode to ensure consistent theme for screenshots.
    self._set_night_mode(False)

    # Wait for the UI to be ready.
    time.sleep(5)

    logging.info(
        f'{self.test_class_name}#{self.current_test_info.name}: Taking'
        ' screenshot of IVI display.'
    )

    # Assuming device1 is the IVI VM
    self.take_device_screenshot(self.test_image_path)

    # Retrieve golden image path from resources
    self.golden_image_path = self.get_golden_image_path(
        test_name=self.current_test_info.name,
        pkg_name='ivi_driver_ui_test_resources',
        image_format='png',
    )

    logging.info(
        f'{self.test_class_name}#{self.current_test_info.name}: Comparing'
        ' screenshot with golden image using TEMPLATE_MATCHING.'
    )

    # Temporarily set comparison strategy to TEMPLATE_MATCHING
    self.user_params['image_comparison_strategy'] = 'TEMPLATE_MATCHING'
    self.user_params['image_comparison_match_threshold'] = '0.95'

    are_images_similar = self.compare_images(
        self.golden_image_path, self.test_image_path, self.diff_image_path
    )

    self.asserts.assert_true(
        are_images_similar,
        'No Media card was not found on the screen. '
        f'Visualization saved at: {self.diff_image_path}',
    )

    logging.info(
        f'{self.test_class_name}: Completed test: {self.current_test_info.name}'
    )


if __name__ == '__main__':
  test_runner.run()