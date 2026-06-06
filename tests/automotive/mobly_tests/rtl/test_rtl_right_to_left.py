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


from spectatio_host_tf.core import test_runner
from functional_test.test_base import functional_test_base
from rtl_common import change_language_rtl

class RTLTest(functional_test_base.FunctionalTestBaseClass):

   def setup_test(self):
       # setup_test will change the language from LTR to RTL
       change_language_rtl(self)

   def test_rtl_screen(self):
       LANGUAGES_INPUT_RTL_TEXT = 'اللغات والإدخال'
       self.mbs.waitUntilTheElementPresent(LANGUAGES_INPUT_RTL_TEXT)
       self.asserts.assert_true(self.mbs.hasUIElementWithText(LANGUAGES_INPUT_RTL_TEXT), 'RTL screen is not displayed')

   def teardown_test(self):
       # teardown_test will change the language to RTL from LTR
       self.mbs.openLanguagesInputForRTL(True)
       self.mbs.openLanguageMenuForRTL(True)
       LANGUAGE_LTR = 'English (United States)'
       self.mbs.setLanguage(LANGUAGE_LTR, '')
       self.mbs.pressHome()

if __name__ == '__main__':
    test_runner.run()


