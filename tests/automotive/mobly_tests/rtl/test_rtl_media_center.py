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

class RTLMediaCenterTest(functional_test_base.FunctionalTestBaseClass):

   def setup_test(self):
       # setup_test will change the language from LTR to RTL
       change_language_rtl(self)

   def test_rtl_screen_media_center(self):
       self.mbs.openTestMediaApp()
       FIRST_MEDIA_SONG = 'A normal 1H song'
       BASIC_SONGS_CATEGORY = 'Basic songs'
       ADVANCE_SONGS_CATEGORY = 'Advanced'

       #Check Media songs are present
       self.mbs.waitUntilTheElementPresent(FIRST_MEDIA_SONG)
       self.asserts.assert_true(self.mbs.hasUIElementWithText(FIRST_MEDIA_SONG), 'Media Center is not displayed the Media songs.')

       # Check Media Categories are present
       self.mbs.waitUntilTheElementPresent(BASIC_SONGS_CATEGORY)
       self.asserts.assert_true(self.mbs.hasUIElementWithText(BASIC_SONGS_CATEGORY), 'Media Center is not displayed the Basic Media Category')

       self.mbs.waitUntilTheElementPresent(ADVANCE_SONGS_CATEGORY)
       self.asserts.assert_true(self.mbs.hasUIElementWithText(ADVANCE_SONGS_CATEGORY), 'Media Center is not displayed the Advanced Media Category')

       #Check Media Setting is displayed
       self.asserts.assert_true(self.mbs.isTestMediaAppSettingsDisplayed(), 'Media Center is not displayed the Settings Icon')


   def teardown_test(self):
       # teardown_test will change the language to RTL from LTR
       change_language_ltr(self)

if __name__ == '__main__':
    test_runner.run()
