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

class RTLMediaSong(functional_test_base.FunctionalTestBaseClass):

   def setup_test(self):
       # setup_test will change the language from LTR to RTL
       change_language_rtl(self)

   def test_rtl_screen_media_center_playlist_songs(self):
       self.mbs.openTestMediaApp()
       MEDIA_SONG = 'Long playback error message'
       self.mbs.selectMediaTrack(MEDIA_SONG)
       self.mbs.pauseMedia()
       self.mbs.waitUntilTheElementPresent(MEDIA_SONG)
       self.asserts.assert_true(self.mbs.hasUIElementWithText(MEDIA_SONG), 'Media Song is not playing in full screen')
       self.mbs.stopMediaApp()

   def teardown_test(self):
       # teardown_test will change the language to RTL from LTR
       change_language_ltr(self)

if __name__ == '__main__':
    test_runner.run()



