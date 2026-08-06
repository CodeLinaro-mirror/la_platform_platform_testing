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

from display_safety_test.test_base import display_safety_test_base
from spectatio_host_tf.core import test_runner


class DisplaySafetyVehicleDataLogVerificationTest(
    display_safety_test_base.DisplaySafetyBaseTestClass
):
  """Verifies that vehicle data demo publisher functions correctly."""

  def setup_class(self):
    self.default_log_level = 'D'
    super().setup_class()
    self.start_vehicle_data()

  def setup_test(self):
    super().setup_test()

    # Clear logcat buffer
    logging.info(f'{self._LOG_TAG}: Clearing logcat buffer.')
    self.device1.adb.clear_logcat()


  def test_demo_publisher_service_bundle_destroyed(self):
    """Validates that sdv_service_bundle destroy command successfully stops the demo vehicle data publisher service bundle."""
    logging.info(
        f'{self._LOG_TAG}: Validating destroy for {self._DEMO_PUBLISHER_SERVICE}'
    )
    # Ensure service is running before destroying
    self.start_vehicle_data()
    self.asserts.assert_true(
        self._is_demo_publisher_service_running(),
        'Demo publisher process failed to start before destroy test.',
    )

    # Destroy the service
    self.stop_vehicle_data()
    self.asserts.assert_false(
        self._is_demo_publisher_service_running(),
        'Demo publisher process is still active after sdv_service_bundle'
        ' destroy command.',
    )

    # Restart service after destroy test
    logging.info(
        f'{self._LOG_TAG}: Restarting demo publisher after destroy test.'
    )
    self.start_vehicle_data()
    self.asserts.assert_true(
        self._is_demo_publisher_service_running(),
        'Demo publisher process failed to restart after destroy test.',
    )


if __name__ == '__main__':
  test_runner.run()
