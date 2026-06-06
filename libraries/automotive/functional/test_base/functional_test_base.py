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
import os
from typing import Optional, Tuple

from file_utils_library import file_util
from screenshot_util_library.screenshot_util import ScreenshotUtil
from spectatio_host_tf.core import test_base
from image_comparison_library import image_comparison

class FunctionalTestBaseClass(test_base.SpectatioHostBaseTestClass):
  """
    Extends the base test class with services specific to Functional Tests.
  """

  _LOG_TAG = 'FunctionalTestBaseClass'
  strategy = ScreenshotUtil.ScreenshotStrategy.DISPLAY_SCREENSHOT_USING_ADB.value
  _IMAGE_COMPARISON_STRATEGIES = {
      'PIL': '_get_pil_comparator',
      'MSE': '_get_mse_comparator',
  }

  build_fingerprint: Optional[str] = None

  def setup_class(self) -> None:
    super().setup_class()

    self.mbs = self.device1.load_bundled_snippets()
    # Register factories for services required by screenshot tests.
    self.register_service_factory('screenshot', ScreenshotUtil)

    # Dependencies like `self.device1` are now available on demand.
    self.device1.adb.root()

    # Clear logcat buffer
    logging.info(f'{self._LOG_TAG}: Clearing logcat buffer.')
    self.device1.adb.clear_logcat()

    # Get and store the build fingerprint
    self.build_fingerprint = self.device1.adb.getprop('ro.build.fingerprint')
    logging.info(f'{self._LOG_TAG}: Device Build Fingerprint: {self.build_fingerprint}')

    # Clear logcat buffer
    logging.info(f'{self._LOG_TAG}: Clearing logcat buffer.')
    self.device1.adb.clear_logcat()

  def _get_fingerprint_safe_name(self) -> str:
    """
    Extracts a filename-safe unique identifier from the build fingerprint.
    For 'google/<flavor>/xxxxx:xxxx/<branch>/<build_id>:userdebug/dev-keys',
    this will extract and sanitize 'flavor'.
    """
    if not self.build_fingerprint:
      raise RuntimeError("Build fingerprint not set. Call super().setup_class().")

    # Split the fingerprint by '/' and take the second element (index 1)
    parts = self.build_fingerprint.split('/')
    if len(parts) > 1:
      extracted_part = parts[1]
    else:
      # Fallback if the format is unexpected, use the whole fingerprint
      logging.warning(f'{self._LOG_TAG}: Unexpected build fingerprint format: {self.build_fingerprint}. Using full fingerprint.')
      extracted_part = self.build_fingerprint

    # Replace characters that are problematic in filenames
    return extracted_part.replace('/', '_').replace(':', '_').replace('.', '_').replace('-', '_')

  def get_golden_image_path(
      self, golden_image_name: str, pkg_name: str = 'platform_functional_test'
  ) -> str:
    """
     Generates the golden image path. Prioritizes test argument, then uses build fingerprint.
    """
    base_name, ext = os.path.splitext(golden_image_name)
    test_arg_key = f'{base_name}_path'
    image_path = self.get_test_arg(test_arg_key)

    if not image_path:
      # Construct the golden image name with the build fingerprint
      fingerprint_safe = self._get_fingerprint_safe_name()
      golden_image_with_fp = f'{base_name}_{fingerprint_safe}{ext}'
      resource_path = f'golden_images/{golden_image_with_fp}'
      image_path = file_util.find_resource_path(pkg_name, resource_path)

    if not file_util.is_valid_path(image_path):
      raise FileNotFoundError(f'Golden image not found at: {image_path}')
    return image_path

  def get_output_path_for_image(self, image_name: str) -> str:
    """
    Generates the output_path path. Includes build fingerprint in the filename.
    """
    base_dir = self.current_test_info.output_path
    base_name, ext = os.path.splitext(image_name)

    # Construct the output image name with the build fingerprint
    fingerprint_safe = self._get_fingerprint_safe_name()
    output_image_with_fp = f'{base_name}_{fingerprint_safe}{ext}'
    return file_util.join_path(base_dir, output_image_with_fp)

  def take_device_screenshot(self, screenshot_path: str):
    """
     Takes a screenshot.
    """
    self.screenshot.take_screenshot(
      screenshot_strategy = self.strategy,
      device = self.device1,
      screenshot_path = screenshot_path,
    )
    return

  def compare_images(self,
      golden_image_path: str,
      test_image_path: str,
      diff_image_path: str,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
    ) -> bool:
      """
        Takes a screenshot.
      """

      logging.info(f'{self._LOG_TAG}: Comparing images.')
      comparator = self._create_image_comparator(
        golden_image_path, test_image_path, exclude_area, include_area
      )

      is_similar = comparator.are_images_similar()
      comparator.save_diff_image(diff_image_path)
      return is_similar

  def _get_pil_comparator(
      self,
      golden_image_path: str,
      test_image_path: str,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
  ) -> image_comparison.ImageComparator:
    """
      Creates a PIL-based image comparator.
    """

    return image_comparison.CompareImagesUsingPIL(
        golden_image_path, test_image_path, exclude_area, include_area
    )

  def _get_mse_comparator(
      self,
      golden_image_path: str,
      test_image_path: str,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
    ) -> image_comparison.ImageComparator:
      """
        Creates an MSE-based image comparator.
      """
      # For MSE, a diff threshold can be provided, defaulting to 1.0.
      diff_threshold = float(
          self.get_test_arg(
            'image_comparison_diff_threshold', default='1.0', required=False
          )
      )
      return image_comparison.CompareImagesUsingMSE(
          golden_image_path, test_image_path, diff_threshold, exclude_area, include_area
  )

  def _parse_area_arg(self, area_str: Optional[str]) -> Optional[Tuple[int, int, int, int]]:
      """Parses a comma-separated string into a tuple of 4 integers."""
      if area_str is None:
        return None
      try:
        parts = [int(p.strip()) for p in area_str.split(',')]
        if len(parts) == 4:
          return tuple(parts)
        else:
          logging.warning(f'{self._LOG_TAG}: Invalid area format from test arg: "{area_str}". Expected 4 comma-separated integers.')
        return None
      except ValueError:
        logging.warning(f'{self._LOG_TAG}: Could not parse area string from test arg: "{area_str}". Expected comma-separated integers.')
      return None

  def _create_image_comparator(self,
      golden_image_path: str,
      test_image_path: str,
      exclude_area: Optional[Tuple[int, int, int, int]] = None,
      include_area: Optional[Tuple[int, int, int, int]] = None,
    ) -> image_comparison.ImageComparator:
      """
        Factory for creating an image comparator based on the test arguments.
      """
      # Use the specified image comparison strategy ('PIL' or 'MSE'),
      # defaulting to 'MSE'.
      strategy_name = self.get_test_arg(
        'image_comparison_strategy', default='MSE', required=False
      )
      logging.info(f'{self._LOG_TAG}: Using {strategy_name} to compare images.')

      comparator_method_name = self._IMAGE_COMPARISON_STRATEGIES.get(
        strategy_name
      )

      if not comparator_method_name:
        raise ValueError(
            f'Unsupported image comparison strategy: {strategy_name}'
      )

      # Check for and potentially override include_area from test arguments
      include_area_arg = self.get_test_arg('image_comparison_include_area', default=None, required=False)
      if include_area_arg:
        parsed_include = self._parse_area_arg(include_area_arg)
        if parsed_include:
          logging.info(f'{self._LOG_TAG}: Overriding include_area from test arg: {include_area_arg} -> {parsed_include}')
          include_area = parsed_include
        else:
          logging.warning(f'{self._LOG_TAG}: Ignoring invalid image_comparison_include_area test arg.')

      # Check for and potentially override exclude_area from test arguments
      exclude_area_arg = self.get_test_arg('image_comparison_exclude_area', default=None, required=False)
      if exclude_area_arg:
        parsed_exclude = self._parse_area_arg(exclude_area_arg)
        if parsed_exclude:
          logging.info(f'{self._LOG_TAG}: Overriding exclude_area from test arg: {exclude_area_arg} -> {parsed_exclude}')
          exclude_area = parsed_exclude
        else:
          logging.warning(f'{self._LOG_TAG}: Ignoring invalid image_comparison_exclude_area test arg.')

      comparator_method = getattr(self, comparator_method_name)
      logging.info(f'{self._LOG_TAG}: Using {comparator_method.__name__} with include_area={include_area}, exclude_area={exclude_area}')
      return comparator_method(golden_image_path, test_image_path, exclude_area, include_area)