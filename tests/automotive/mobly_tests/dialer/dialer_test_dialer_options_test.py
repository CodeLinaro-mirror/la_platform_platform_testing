#  Copyright (C) 2025 The Android Open Source Project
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




from bluetooth_test import bluetooth_base_test
from utilities.main_utils import common_main
from mobly import asserts


class BluetoothDialerOptionsTest(bluetooth_base_test.BluetoothBaseTest):


   def setup_test(self):
       # Pair the devices
       self.bt_utils.pair_primary_to_secondary()
       super().enable_recording()


   def test_dialer_options(self):
       """Test of dialer options
        Steps include:
        1. Launch Dialer app from App Launcher
        2. Verify: Dialer Launches
        3. Record Dialer Categories
        Verify: 'Recents','Contacts','Favorites','Dial pad'  tabs are  showing
        4. Verify: Search Lens, Settings displayed
        5. Tap on Recents, Contacts, Favorites, Dial pad"""

       self.call_utils.open_phone_app()

       # Verify: 'Recents','Contacts','Favorites','Dial pad' tabs are  showing
       asserts.assert_true(self.call_utils.verify_dialer_recents_tab(),
                       'Recents menu is not displayed')
       asserts.assert_true(self.call_utils.verify_dialer_contacts_tab(),
                           'Contacts menu is not displayed')
       asserts.assert_true(self.call_utils.verify_dialer_favorites_tab(),
                           'Favorites menu is not displayed')
       asserts.assert_true(self.call_utils.verify_dialer_dialpad_tab(),
                           'Dialpad menu is not displayed')

       # Verify: Search Lens, Settings icons are displayed
       asserts.assert_true(self.call_utils.verify_dialer_settings(), 'Setting Menu icon is not Displayed')
       asserts.assert_true(self.call_utils.verify_dialer_search_lens(), 'Search Lens icon is not displayed')

       # Tap on Recents, Contacts, Favorites, Dial pad and check if the tabs are opened
       self.call_utils.open_recents()
       asserts.assert_true(self.discoverer.mbs.hasUIElementWithText("411") or self.discoverer.mbs.hasUIElementWithText("No recents"),
                                         'Recents menu is not displayed')
       self.call_utils.open_contacts()
       asserts.assert_true(self.discoverer.mbs.hasUIElementWithText("My name") or self.discoverer.mbs.hasUIElementWithText("Adam Allen"),
                                  'Contacts menu is not opened')
       self.call_utils.open_favorites()
       asserts.assert_true(self.discoverer.mbs.hasUIElementWithText("Add a favorite"), 'Favourites menu is not opened')

       self.call_utils.open_dialpad()
       asserts.assert_true(self.discoverer.mbs.hasUIElementWithText("Dial a number"), 'Dial pad menu is not opened')


   def teardown_test(self):
       self.call_utils.wait_with_log(5)
       self.call_utils.press_home()
       super().teardown_test()

if __name__ == '__main__':
   common_main()
