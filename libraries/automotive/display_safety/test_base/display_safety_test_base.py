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

import contextlib
import enum
import logging
import re
import time
from typing import Any, Dict, Type
from mobly import asserts

from display_safety_test_client.client import display_safety_client
from display_safety_utils import screenshot_util

from file_utils_library import file_util

from host_orchestrator_util_library import host_orchestrator_util

from image_comparison_library import image_comparison

from spectatio_host_tf.core import test_base
from spectatio_host_tf.utils import error_handler


class DisplaySafetyBaseTestClass(test_base.SpectatioHostBaseTestClass):
  """
    Extends the base test class with services specific to Display Safety.
  """

  _LOG_TAG = 'DisplaySafetyBaseTestClass'

  class DeviceType(enum.Enum):
    SDV_MEDIA = 'sdv_media'
    SDV_IVI = 'sdv_ivi'
    UNKNOWN = 'unknown'

  _DEFAULT_HOST_PORT = '7002'
  _DEFAULT_DEVICE_PORT = '7002'
  _DEFAULT_WAIT_TIME_SECS = 10
  _DEMO_PUBLISHER_SERVICE = (
      'local-vm:com.google.sdv.display_safety.HarryDemoPublisher/instance-1'
  )
  _DEMO_PUBLISHER_SERVICE_PROCESS_NAME = 'HarryDemoPublisher'

  _DEVICE_TYPE_TO_SCREENSHOT_STRATEGY: Dict[DeviceType, str] = {
      DeviceType.SDV_MEDIA: screenshot_util.DisplaySafetyScreenshotUtil.DisplaySafetyScreenshotStrategy.HAR_DISPLAY_SCREENSHOT_USING_ADB.value,
      DeviceType.SDV_IVI: screenshot_util.DisplaySafetyScreenshotUtil.ScreenshotStrategy.DISPLAY_SCREENSHOT_USING_ADB.value,
  }

  _EXECUTION_MODE_TO_SCREENSHOT_STRATEGY: Dict[
      str, str
  ] = {
      'local': screenshot_util.DisplaySafetyScreenshotUtil.ScreenshotStrategy.DISPLAY_SCREENSHOT_USING_CVD.value,
      'host_orchestrator': screenshot_util.DisplaySafetyScreenshotUtil.ScreenshotStrategy.DISPLAY_SCREENSHOT_USING_HOST_ORCHESTRATOR.value,
  }

  _IMAGE_COMPARISON_STRATEGIES = {
      'PIL': '_get_pil_comparator',
      'MSE': '_get_mse_comparator',
      'TEMPLATE_MATCHING': '_get_template_matching_comparator',
  }

  TELLTALE_SIGNS = [
      'oil_pressure', 'engine_temp', 'check_engine', 'charging_failure',
      'seatbelt_driver', 'seatbelt_passenger', 'low_tire_pressure', 'airbag',
      'abs', 'brake', 'traction', 'fog_lights', 'park_lights', 'hibeam',
      'lowbeam', 'turn_signal_left', 'turn_signal_right', 'adas',
      'max_speed_displayed', 'speed_limit_displayed', 'emergency_light',
  ]

  class Gear(enum.Enum):
    DRIVE = 'D'
    PARK = 'P'
    REVERSE = 'R'
    NEUTRAL = 'N'

  def get_test_arg(
      self, name: str, default: Any = None, required: bool = False
  ) -> Any:
    if name in self.user_params:
      return self.user_params[name]
    return super().get_test_arg(name, default=default, required=required)

  def _create_gemini_service(self):
    """
      Factory for creating the Gemini utility, configured via test args.
    """
    from ai_util_library import gemini_util
    api_key = self.get_test_arg('gemini_api_key', required=True)
    return gemini_util.GeminiUtil(api_key=api_key)

  def _create_host_orchestrator_service(
      self,
  ) -> host_orchestrator_util.HostOrchestratorUtil:
    """
      Factory for creating the Host Orchestrator utility
    """
    ho_base_url = self.user_params['ho_base_url']
    return host_orchestrator_util.HostOrchestratorUtil(ho_base_url)

  def _determine_device_type(self) -> DeviceType:
    fingerprint = self.device1.adb.getprop('ro.build.fingerprint') or ''
    logging.info('%s: Device fingerprint: %s', self._LOG_TAG, fingerprint)
    if '_media' in fingerprint or '_har' in fingerprint:
      return self.DeviceType.SDV_MEDIA
    elif '_auto' in fingerprint or '_ivi' in fingerprint:
      return self.DeviceType.SDV_IVI
    else:
      logging.warning('%s: Unrecognized fingerprint target, defaulting to UNKNOWN', self._LOG_TAG)
      return self.DeviceType.UNKNOWN

  def setup_class(self) -> None:
    super().setup_class()

    if hasattr(self, 'device2'):
      fingerprint1 = self.device1.adb.getprop('ro.build.fingerprint') or ''
      fingerprint2 = self.device2.adb.getprop('ro.build.fingerprint') or ''
      logging.info('%s: Device1 fingerprint: %s', self._LOG_TAG, fingerprint1)
      logging.info('%s: Device2 fingerprint: %s', self._LOG_TAG, fingerprint2)
      if ('_auto' in fingerprint1 or '_ivi' in fingerprint1) and ('_media' in fingerprint2 or '_har' in fingerprint2):
        logging.info('%s: Swapping device controllers: Assigning SDV_MEDIA to device1 and SDV_IVI to device2.', self._LOG_TAG)
        self.device1, self.device2 = self.device2, self.device1
      else:
        logging.info('%s: Device controllers already aligned: Assigning SDV_MEDIA to device1 and SDV_IVI to device2.', self._LOG_TAG)

    logging.info(
        '%s: Registering and setting up Display Safety services.', self._LOG_TAG)

    # Register factories for services required by this test suite.
    self.register_service_factory(
        'screenshot', screenshot_util.DisplaySafetyScreenshotUtil
    )
    self.register_service_factory('gemini', self._create_gemini_service)
    self.register_service_factory(
        'host_orchestrator', self._create_host_orchestrator_service
    )

    # Dependencies like `self.device1` are now available on demand.
    self.device1.adb.root()

    self.device_type = self._determine_device_type()

    self.is_grpc_available = True
    self.stop_fake_publisher = getattr(self, 'stop_fake_publisher', True)
    if self.device_type == self.DeviceType.SDV_MEDIA:
      if self.stop_fake_publisher:
        # Stop the background demo publisher cleanly
        logging.info('%s: Stopping background demo publisher.', self._LOG_TAG)
        try:
          self.stop_vehicle_data()
        except Exception as e:
          logging.warning(
              '%s: Failed to stop background demo publisher: %s',
              self._LOG_TAG,
              e,
          )

      if self.is_grpc_available:
        # Reset UI to default state
        logging.info('%s: Resetting UI to default state.', self._LOG_TAG)
        try:
          self.reset_display_safety_ui_to_default_state()
        except Exception as e:
          logging.warning('%s: Failed to reset UI. Tests will be skipped. Error: %s', self._LOG_TAG, e)
          self.is_grpc_available = False
    else:
      logging.info('%s: Target is %s. Skipping service stop and UI reset.', self._LOG_TAG, self.device_type.value)
      self.is_grpc_available = False

    # Clear logcat buffer
    logging.info('%s: Clearing logcat buffer.', self._LOG_TAG)
    self.device1.adb.clear_logcat()

  def setup_test(self):
    if self.device_type == self.DeviceType.SDV_MEDIA and not getattr(self, "is_grpc_available", True):
      from mobly import signals
      raise signals.TestSkip("Fake vehicle data service is not available on this device.")
    if hasattr(super(), "setup_test"):
      super().setup_test()

  @contextlib.contextmanager
  def display_safety_client(self):
    """
      Provides a managed DisplaySafetyClient instance.
    """
    host_port: str = self.get_test_arg(
        'host_port', default=self._DEFAULT_HOST_PORT
    )
    device_port: str = self.get_test_arg(
        'device_port', default=self._DEFAULT_DEVICE_PORT)
    with display_safety_client.DisplaySafetyClient(
        self.device1, host_port=host_port, device_port=device_port
    ) as client:
      yield client

  def get_golden_image_path(
      self, test_name: str, pkg_name: str = 'display_safety_test',
     image_format: str = 'jpg',
  ) -> str:
    image_path = self.get_test_arg(f'{test_name}_golden_image_path')
    if not image_path:
      image_path = file_util.find_resource_path(
          pkg_name, f'golden_images/{test_name}.{image_format}'
      )
    if not file_util.is_valid_path(image_path):
      raise FileNotFoundError(f'Golden image not found at: {image_path}')
    return image_path

  def get_output_path_for_image(self, image_name: str) -> str:
    base_dir = self.current_test_info.output_path
    return file_util.join_path(base_dir, image_name)

  def take_device_screenshot(self, screenshot_path: str):
    """
      Takes a screenshot, auto-detecting the correct method by device type.
    """
    screenshot_strategy = self._DEVICE_TYPE_TO_SCREENSHOT_STRATEGY.get(self.device_type)
    if screenshot_strategy:
      # Access the 'screenshot' service dynamically.
      self.screenshot.take_screenshot(
          screenshot_strategy,
          device=self.device1,
          screenshot_path=screenshot_path,
      )
    else:
      raise error_handler.SpectatioFrameworkError(
          f'Unsupported device type "{self.device_type}". Cannot take screenshot.'
      )

  def take_cluster_screenshot(self, screenshot_path: str) -> None:
    """
      Takes cluster screenshot, auto-detecting the correct method based on
      execution mode ( local or remote ).
    """

    if self.user_params.get('ho_base_url'):
      ho_base_url: str = self.user_params['ho_base_url']
      self.screenshot.take_screenshot(
          self._EXECUTION_MODE_TO_SCREENSHOT_STRATEGY['host_orchestrator'],
          screenshot_path=screenshot_path,
          host_orchestrator=self.host_orchestrator,
          cvd_index=int(
              self.get_test_arg('cvd_index', default=1, required=False)
          ),
          display_index=int(
              self.get_test_arg('cvd_display_index', default=1, required=False)
          ),
      )
    else:
      # Since ho_base_url is not provided, test is running locally.
      # Take cluster screenshot locally.
      self.screenshot.take_screenshot(
          self._EXECUTION_MODE_TO_SCREENSHOT_STRATEGY['local'],
          screenshot_path=screenshot_path,
          instance_name=self.get_test_arg(
              'cluster_instance_name', default='vm1', required=False
          ),
          display_id=self.get_test_arg(
              'cluster_display_id', default='1', required=False
          ),
      )

  def _get_pil_comparator(
      self, golden_image_path: str, test_image_path: str
  ) -> image_comparison.ImageComparator:
    """
      Creates a PIL-based image comparator.
    """
    # For PIL, an area can be excluded from comparison, which is useful for
    # ignoring dynamic elements like dates.
    # The format is a string: '(left,top,right,bottom)'.
    # (720,540,900,560) is the default area where the date is shown.
    exclude_area_str = self.get_test_arg(
        'image_comparison_exclude_area',
        default='(720,540,900,560)',
        required=False,
    )
    exclude_area = tuple(
        int(x.strip()) for x in exclude_area_str.strip('()').split(',')
    )
    return image_comparison.CompareImagesUsingPIL(
        golden_image_path, test_image_path, exclude_area
    )

  def _get_mse_comparator(
      self, golden_image_path: str, test_image_path: str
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
        golden_image_path, test_image_path, diff_threshold
    )

  def _get_template_matching_comparator(
      self, golden_image_path: str, test_image_path: str
  ) -> image_comparison.ImageComparator:
    """
      Creates a template-matching-based image comparator.
    """
    match_threshold = float(
        self.get_test_arg(
            'image_comparison_match_threshold', default='0.95', required=False
        )
    )
    return image_comparison.CompareImagesUsingTemplateMatching(
        golden_image_path, test_image_path, match_threshold
    )

  def _create_image_comparator(
      self, golden_image_path: str, test_image_path: str
  ) -> image_comparison.ImageComparator:
    """
      Factory for creating an image comparator based on the test arguments.
    """
    # Use the specified image comparison strategy ('PIL' or 'MSE'),
    # defaulting to 'MSE'.
    strategy_name = self.get_test_arg(
        'image_comparison_strategy', default='MSE', required=False
    )
    logging.info('%s: Using %s to compare images.', self._LOG_TAG, strategy_name)

    comparator_method_name = self._IMAGE_COMPARISON_STRATEGIES.get(
        strategy_name
    )

    if not comparator_method_name:
      raise ValueError(
          f'Unsupported image comparison strategy: {strategy_name}'
      )

    comparator_method = getattr(self, comparator_method_name)
    return comparator_method(golden_image_path, test_image_path)

  def compare_images(
      self,
      golden_image_path: str,
      test_image_path: str,
      diff_image_path: str,
  ) -> bool:
    """
      Compares two images using the specified strategy.

      Args:
          golden_image_path: The path to the golden image.
          test_image_path: The path to the test image.
          diff_image_path: The path to the diff image.

      Returns:
          True if the images are similar, False otherwise.
    """

    logging.info('%s: Comparing images.', self._LOG_TAG)
    comparator = self._create_image_comparator(
        golden_image_path, test_image_path
    )
    is_similar = comparator.are_images_similar()
    comparator.save_diff_image(diff_image_path)
    return is_similar

  def reset_display_safety_ui_to_default_state(self):
    """
      Resets the vehicle UI to a default state by sending neutral data.
    """
    logging.info('%s: Resetting UI to default state.', self._LOG_TAG)
    with self.display_safety_client() as client:
      client.post_vehicle_speed('vehicle_speed', 0.0)
      client.post_current_gear('vehicle_gear', self.Gear.PARK.value)
      client.post_engine_rpm('engine_rpm', 0)
      for telltale in self.TELLTALE_SIGNS:
        client.post_telltale_status(telltale, is_on=False)
    logging.info('%s: UI reset complete.', self._LOG_TAG)
  def test_driver_ui_is_started_on_user0_display2(self):
    """
      Verifies that DriverUI is running as user 0 on display 2.
      If not running, it starts it on user 0, display 2.
    """
    if self.device_type != self.DeviceType.SDV_IVI:
      # Skip this check on other devices (e.g. Media/HAR VM)
      return

    # Check if DriverUI is running as user 0 on display 2
    output = self.device1.adb.execute_shell_command(
        'dumpsys activity activities'
    )
    displays = re.split(r'Display #', output)
    dui_running = False
    for display_section in displays[1:]:
      lines = display_section.split('\n')
      if not lines:
        continue
      display_id = lines[0].split()[0]
      if display_id == '2':
        # Search for com.android.car.driverui/.MainActivity under display 2 and user 0
        for line in lines:
          if 'com.android.car.driverui/.MainActivity' in line and 'u0 ' in line:
            dui_running = True
            break
        break

    if not dui_running:
      logging.info('DriverUI is not running as user 0 on display 2. Starting it...')
      # Start DriverUI on display 2, user 0
      self.device1.adb.execute_shell_command(
          'am start-activity --display 2 --user 0 -n com.android.car.driverui/.MainActivity'
      )
      time.sleep(5) # Wait for it to launch

      # Verify again
      output = self.device1.adb.execute_shell_command('dumpsys activity activities')
      displays = re.split(r'Display #', output)
      for display_section in displays[1:]:
        lines = display_section.split('\n')
        if not lines:
          continue
        display_id = lines[0].split()[0]
        if display_id == '2':
          for line in lines:
            if 'com.android.car.driverui/.MainActivity' in line and 'u0 ' in line:
              dui_running = True
              break
          break

      self.asserts.assert_true(
          dui_running,
          'Failed to start DriverUI as user 0 on display 2.'
      )
    else:
      logging.info('DriverUI is already running as user 0 on display 2.')

  def _is_demo_publisher_service_running(self) -> bool:
    ps_output = self.device1.adb.execute_shell_command('ps -A') or ''
    return self._DEMO_PUBLISHER_SERVICE_PROCESS_NAME in ps_output

  def start_vehicle_data(self) -> None:
    """Starts the demo vehicle data publisher service bundle for testing."""
    if self.device_type != self.DeviceType.SDV_MEDIA:
      logging.info(
          '%s: Skipping vehicle data service start; target is %s.',
          self._LOG_TAG,
          self.device_type.value,
      )
      return

    # TODO(b/540796663): Remove test-side re-rooting once device preparer XML handles restoring root after reboot.
    try:
      self.device1.adb.root()
    except Exception as e:
      logging.warning('%s: Failed to run adb root: %s', self._LOG_TAG, e)

    logging.info('%s: Starting sdv_orchestration_agent.', self._LOG_TAG)
    try:
      self.device1.adb.execute_shell_command('start sdv_orchestration_agent')
    except Exception as e:
      logging.warning(
          '%s: Failed to start sdv_orchestration_agent: %s', self._LOG_TAG, e
      )

    if not self._is_demo_publisher_service_running():
      logging.info(
          '%s: Starting %s...', self._LOG_TAG, self._DEMO_PUBLISHER_SERVICE
      )
      self.device1.adb.execute_shell_command(
          f'sdv_service_bundle start {self._DEMO_PUBLISHER_SERVICE}'
      )
      start_time = time.time()
      while time.time() - start_time < 10:
        if self._is_demo_publisher_service_running():
          break
        time.sleep(1)
    else:
      logging.info(
          '%s: %s is already running.',
          self._LOG_TAG,
          self._DEMO_PUBLISHER_SERVICE,
      )

  def stop_vehicle_data(self) -> None:
    """Stops the demo vehicle data publisher service bundle for testing."""
    if self.device_type != self.DeviceType.SDV_MEDIA:
      logging.info(
          '%s: Skipping vehicle data service stop; target is %s.',
          self._LOG_TAG,
          self.device_type.value,
      )
      return

    # TODO(b/540796663): Remove test-side re-rooting once device preparer XML handles restoring root after reboot.
    try:
      self.device1.adb.root()
    except Exception as e:
      logging.warning('%s: Failed to run adb root: %s', self._LOG_TAG, e)

    logging.info('%s: Stopping sdv_orchestration_agent.', self._LOG_TAG)
    try:
      self.device1.adb.execute_shell_command('stop sdv_orchestration_agent')
    except Exception as e:
      logging.warning(
          '%s: Failed to stop sdv_orchestration_agent: %s', self._LOG_TAG, e
      )

    logging.info(
        '%s: Stopping %s...', self._LOG_TAG, self._DEMO_PUBLISHER_SERVICE
    )
    self.device1.adb.execute_shell_command(
        f'sdv_service_bundle destroy {self._DEMO_PUBLISHER_SERVICE}'
    )
    start_time = time.time()
    while time.time() - start_time < 10:
      if not self._is_demo_publisher_service_running():
        break
      time.sleep(1)

  def teardown_class(self):
    if self.device_type == self.DeviceType.SDV_MEDIA:
      if self.stop_fake_publisher:
        logging.info('%s: Restarting background demo publisher.', self._LOG_TAG)
        try:
          self.start_vehicle_data()
        except Exception as e:
          logging.warning(
              '%s: Failed to restart background demo publisher: %s',
              self._LOG_TAG,
              e,
          )
    super().teardown_class()
