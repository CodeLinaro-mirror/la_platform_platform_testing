#  Copyright (C) 2026 The Android Open Source Project
#
#  Licensed under the Apache License, Version 2.0 (the "License");
#  you may not use this file except in compliance with the License.
#  You may obtain a copy of the License at
#
#       http://www.apache.org/licenses/LICENSE-2.0
#
#  Unless required by applicable law or agreed to in writing, software
#  distributed under the License is distributed on an "AS IS" BASIS,
#  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
#  See the License for the specific language governing permissions and
#  limitations under the License.

from file_utils_library.file_util import find_resource_path
from image_comparison_library import image_comparison
from spectatio_host_tf.core import test_runner
from functional_test.test_base import functional_test_base
from rtl_common import change_language_rtl
from rtl_common import change_language_ltr

class RTLTestForStatusBar(functional_test_base.FunctionalTestBaseClass):

   def setup_test(self):
       # setup_test will change the language from LTR to RTL
       change_language_rtl(self)

   def test_rtl_screen_network_time_location(self):
       self.mbs.waitUntilTheElementPresent('Driver')
       self.mbs.setDrivingStateToMoving()
       SPEED = 20
       self.mbs.setSpeed(SPEED)
       self.mbs.pressHome()
       rtl_network_time_location_golden_image_path = self.get_golden_image_path(
          golden_image_name = 'test_rtl_network_time_location_golden.png',
          pkg_name = 'rtl_golden_images'
        )
       rtl_network_time_location_test_path = self.get_output_path_for_image(
          image_name='rtl_network_time_location_test.png'
       )

       rtl_network_time_location_diff_path = self.get_output_path_for_image(
           image_name='rtl_network_time_location_diff.png'
       )

       self.take_device_screenshot(rtl_network_time_location_test_path)

       is_similar = self.compare_images(
            rtl_network_time_location_golden_image_path,
            rtl_network_time_location_test_path,
            rtl_network_time_location_diff_path,
            include_area=(0, 0, 1080, 57),
       )
       self.asserts.assert_true(is_similar, 'RTL Network Time Location screen does not match the golden image.')

   def teardown_test(self):
       # teardown_test will change the language to RTL from LTR
       self.mbs.setDrivingStateToParked()
       change_language_ltr(self)

if __name__ == '__main__':
    test_runner.run()