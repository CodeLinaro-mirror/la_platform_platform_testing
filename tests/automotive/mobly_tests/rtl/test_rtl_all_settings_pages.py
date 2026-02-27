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


class RTLSettingScreen(functional_test_base.FunctionalTestBaseClass):

   # All Sub Settings - Key = setting_english, values: setting_arabic and setting_arabic_content
   data = {
   'Connected devices':  ['الأجهزة المتصلة', 'إقران جهاز جديد'],
   'Network & Internet': ['الشبكة والإنترنت', 'نقطة الاتصال'],
   'Notifications':      ['الإشعارات', 'جميع التطبيقات'],
   'Sound':              ['الصوت', 'تشغيل الوسائط على'],
   'Display':            ['العرض', 'التاريخ والوقت'],
   'Profile & Accounts': ['الحساب والملف الشخصي', 'إعادة تسمية'],
   'Location':           ['الموقع الجغرافي', 'إدارة أذونات التطبيقات الفردية'],
   'Privacy':            ['الخصوصية', 'الكاميرا'],
   'Accessibility':      ['أدوات تسهيل الاستخدام', 'الإعدادات المفضّلة للشرح'],
   'Security':           ['الأمان', 'تحديث أمني'],
   'Apps':               ['التطبيقات','التطبيقات'],
   'Assistant & voice':  ['"مساعد Google" والصوت', 'تطبيق المساعد الرقمي'],
   'Google Services':    ['Google', 'مدير كلمات المرور'],
   }

   setting_apps_nav_back_button_not_present = ['Notifications', 'Apps']

   def setup_test(self):
       # setup_test will change the language from LTR to RTL
       change_language_rtl(self)

   def test_rtl_screen_all_settings_page(self):
       for key, values in self.data.items():
           setting_english = key
           setting_arabic = values[0]
           setting_arabic_content = values[1]
           self.mbs.openSettingWithName(setting_arabic)
           self.mbs.waitUntilTheElementPresent(setting_arabic_content)
           self.asserts.assert_true(self.mbs.hasUIElementWithText(setting_arabic_content), f'Sub Setting - {setting_english} is NOT displayed in RTL')
           self.mbs.clickUIElementWithText(setting_arabic_content)
           if setting_english in self.setting_apps_nav_back_button_not_present:
              continue
           self.asserts.assert_true(self.mbs.isSettingsBackNavIconDisplayed(), 'Settings back navigation button is NOT displayed')
           self.mbs.pressSettingsBackNavIcon()

   def teardown_test(self):
       # teardown_test will change the language to RTL from LTR
       change_language_ltr(self)

if __name__ == '__main__':
    test_runner.run()

