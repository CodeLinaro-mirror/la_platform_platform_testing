#  Copyright (C) 2023 The Android Open Source Project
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

import logging
import pprint
import time

from utilities import constants
from mobly import asserts
from mobly.controllers import android_device
from utilities.media_utils import MediaUtils

# Number of seconds for the target to stay discoverable on Bluetooth.
DISCOVERABLE_TIME = 300
TIME_FOR_PROMPT_TO_LOAD = 2
ALLOW_TEXT = "Allow"
DEFAULT_HU_BT_NAME = "Seahawk"


class BTUtils:
    """A utility that provides access to Bluetooth connectivity controls."""

    def __init__(self, discoverer, target, hu_bt_name=DEFAULT_HU_BT_NAME):
        self.discoverer = discoverer
        self.target = target
        self.target_addr = None
        self.hu_bt_name = hu_bt_name
        self.media_utils = MediaUtils(self.target, self.discoverer)

    # Disable Android Auto pop-up on HU
    def disable_android_auto_popup_on_hu(self):
        logging.info('Disable Android Auto pop-up on HU with adb')
        self.media_utils.execute_shell_on_hu_device(constants.DISABLE_ANDROID_AUTO_POP_UP)

    # Skip Assistant pop-up
    # TODO @vitalidim remove this function after b/314386661 resolved
    def handle_assistant_pop_up(self):
        logging.info('Checking for Assistant pop-up on HU')
        if self.discoverer.mbs.isAssistantImprovementPopUpPresent():
            logging.info('Assistant pop-up is present on HU')
            logging.info('Click on <CONTINUE> button on HU')
            self.discoverer.mbs.skipImprovementCallingAndTextingPopUp()
            asserts.assert_false(self.discoverer.mbs.isAssistantImprovementPopUpPresent(),
                                 'Assistant pop-up should be closed')
        else:
            logging.info('Assistant pop-up is not present on HU')

    def get_info_from_devices(self, discovered_devices):
        discovered_names = [device['Name'] for device in discovered_devices]
        discovered_addresses = [device['Address'] for device in discovered_devices]
        return discovered_names, discovered_addresses

    def discover_secondary_from_primary(self):
        target_name = self.target.mbs.btGetName()
        self.target.log.info('Become discoverable with name "%s" for %ds.',
                             target_name, DISCOVERABLE_TIME)
        self.target.mbs.btBecomeDiscoverableWithLongerWait(DISCOVERABLE_TIME)
        self.discoverer.log.info('Looking for Bluetooth devices.')
        discovered_devices = self.discoverer.mbs.btDiscoverAndGetResults()
        self.discoverer.log.debug('Found Bluetooth devices: %s',
                                  pprint.pformat(discovered_devices, indent=2))
        discovered_names, _ = self.get_info_from_devices(discovered_devices)
        logging.info('Verifying the target is discovered by the discoverer.')
        asserts.assert_true(
            target_name in discovered_names,
            'Failed to discover the target device %s over Bluetooth.' %
            target_name)

    def find_device_by_address(self, devices, address):
        """Finds the device in a list with a matching 'Address'."""
        for device in devices:
            if device['Address'] == address:
                return device  # Found the device, return immediately.
        return None

    def wait_for_full_unbond(self, timeout_s=15, settle_s=1):
        """Polls both discoverer and target until all mutual bonds are removed."""
        start_time = time.time()
        try:
            discoverer_addr = self.discoverer.mbs.btGetAddress()
            target_addr = self.target.mbs.btGetAddress()
        except Exception as e:
            logging.warning('Error fetching device addresses in wait_for_full_unbond: %s', e)
            return False
        while time.time() - start_time < timeout_s:
            try:
                _, disc_paired_addrs = self.get_info_from_devices(self.discoverer.mbs.btGetPairedDevices())
                _, tgt_paired_addrs = self.get_info_from_devices(self.target.mbs.btGetPairedDevices())
                if target_addr not in disc_paired_addrs and discoverer_addr not in tgt_paired_addrs:
                    logging.info('Both devices successfully verified unbonded.')
                    if settle_s > 0:
                        # Hardware/virtualized HCI baseband requires settle time for ACL link
                        # teardown after Java BOND_NONE state transition completes.
                        time.sleep(settle_s)
                    return True
            except Exception as e:
                logging.debug('Transient error polling paired devices in wait_for_full_unbond: %s', e)
            time.sleep(1)
        logging.error('Timeout waiting for full bilateral unbond within %ds.', timeout_s)
        return False

    def unpair_all_known_devices(self, hu_bt_name=None):
        """Unpairs test devices and clears stale bonds on target and discoverer."""
        target_hu_name = hu_bt_name or self.hu_bt_name
        try:
            self.discoverer.mbs.btEnableWithLongerWait()
        except Exception as e:
            logging.warning("Discoverer btEnableWithLongerWait warning: %s", e)
        try:
            self.wakeup_target_device_screen()
            self.target.mbs.btEnableWithLongerWait()
        except Exception as e:
            logging.warning("Target btEnableWithLongerWait warning: %s", e)

        logging.info("Cleaning up paired devices on Target")
        try:
            discoverer_addr = self.discoverer.mbs.btGetAddress()
            try:
                discoverer_name = self.discoverer.mbs.btGetName()
            except Exception as e:
                logging.debug("Discoverer btGetName debug: %s", e)
                discoverer_name = None
            target_paired = self.target.mbs.btGetPairedDevices()
            for dev in target_paired:
                name = dev.get('Name', '')
                addr = dev.get('Address', '')
                if (addr == discoverer_addr or
                        (discoverer_name and name == discoverer_name) or
                        (target_hu_name and name == target_hu_name)):
                    logging.info("Removing bond <%s> (%s) from Target", addr, name)
                    try:
                        self.target.mbs.btUnpairDevice(addr)
                    except Exception as e:
                        logging.warning("Failed to unpair %s from Target: %s", addr, e)
        except Exception:
            logging.exception("Error fetching paired devices from Target")

        # Intentionally clear all paired devices on the Discoverer (HU DUT) to ensure a clean
        # slate for the test, while Target cleanup above only removes bonds matching the HU.
        logging.info("Cleaning up paired devices on Discoverer")
        try:
            disc_paired = self.discoverer.mbs.btGetPairedDevices()
            for dev in disc_paired:
                addr = dev.get('Address', '')
                logging.info("Removing bond <%s> from Discoverer", addr)
                try:
                    self.discoverer.mbs.btUnpairDevice(addr)
                except Exception as e:
                    logging.warning("Failed to unpair %s from Discoverer: %s", addr, e)
        except Exception:
            logging.exception("Error fetching paired devices from Discoverer")

    def pair_primary_to_secondary(self):
        """Enable discovery on the target so the discoverer can find it."""
        self.check_device_pairing_state()
        # Turn bluetooth on in both machines
        logging.info('Enabling Bluetooth logs')
        self.enable_bt_logs()
        logging.info('Enabling Bluetooth on both devices')
        self.discoverer.mbs.btEnableWithLongerWait()
        self.wakeup_target_device_screen()
        self.target.mbs.btEnableWithLongerWait()
        self.disable_android_auto_popup_on_hu()
        logging.info('Setting devices to be discoverable')
        try:
            self.target.mbs.btBecomeDiscoverableWithLongerWait(DISCOVERABLE_TIME)
        except Exception as e:
            logging.warning("Target btBecomeDiscoverableWithLongerWait warning: %s", e)
        try:
            self.discoverer.mbs.btBecomeDiscoverableWithLongerWait(DISCOVERABLE_TIME)
        except Exception as e:
            logging.warning("Discoverer btBecomeDiscoverableWithLongerWait warning: %s", e)
        try:
            self.target.mbs.btStartAutoAcceptIncomingPairRequest()
        except Exception as e:
            logging.warning("Target btStartAutoAcceptIncomingPairRequest warning: %s", e)
        try:
            self.discoverer.mbs.btStartAutoAcceptIncomingPairRequest()
        except Exception as e:
            logging.warning("Discoverer btStartAutoAcceptIncomingPairRequest warning: %s", e)
        target_address = self.target.mbs.btGetAddress()
        self.target_addr = target_address
        discoverer_address = self.discoverer.mbs.btGetAddress()
        logging.info('Scanning for discoverable devices')
        # Discovery of target device is tried 5 times.
        for attempt in range(1, 6):
            logging.info('Attempt %d', attempt)
            if attempt > 1:
                logging.info('Cleaning up any partial bonds and refreshing discoverability before retry attempt %d', attempt)
                self.unpair_all_known_devices()
                if not self.wait_for_full_unbond():
                    logging.warning('Full bilateral unbond did not complete before retry attempt %d', attempt)
                self.wakeup_target_device_screen()
                try:
                    self.target.mbs.btBecomeDiscoverableWithLongerWait(DISCOVERABLE_TIME)
                except Exception as e:
                    logging.warning("Target btBecomeDiscoverableWithLongerWait warning on retry: %s", e)
                try:
                    self.discoverer.mbs.btBecomeDiscoverableWithLongerWait(DISCOVERABLE_TIME)
                except Exception as e:
                    logging.warning("Discoverer btBecomeDiscoverableWithLongerWait warning on retry: %s", e)
                try:
                    self.target.mbs.btStartAutoAcceptIncomingPairRequest()
                except Exception as e:
                    logging.debug("Target btStartAutoAcceptIncomingPairRequest debug on retry: %s", e)
                try:
                    self.discoverer.mbs.btStartAutoAcceptIncomingPairRequest()
                except Exception as e:
                    logging.debug("Discoverer btStartAutoAcceptIncomingPairRequest debug on retry: %s", e)
            discovered_devices = self.discoverer.mbs.btDiscoverAndGetResults()
            if not self.find_device_by_address(discovered_devices, target_address):
                logging.info("Target device '%s' not found in discoverer's initial scan on attempt %d.", target_address, attempt)
                time.sleep(2)
                continue
            try:
                self.discoverer.mbs.btCancelDiscovery()
            except Exception as e:
                logging.warning("btCancelDiscovery warning: %s", e)
            logging.info("Device '%s' found. Pairing.", target_address)
            try:
                self.discoverer.mbs.btPairDevice(target_address)
            except Exception as e:
                logging.warning("btPairDevice raised exception on attempt %d: %s", attempt, e)

            # Poll up to 10s to verify if bond completed on both discoverer and target
            discoverer_paired = False
            target_paired = False
            for _ in range(20):
                try:
                    _, disc_addrs = self.get_info_from_devices(self.discoverer.mbs.btGetPairedDevices())
                    _, tgt_addrs = self.get_info_from_devices(self.target.mbs.btGetPairedDevices())
                    discoverer_paired = target_address in disc_addrs
                    target_paired = discoverer_address in tgt_addrs
                    if discoverer_paired and target_paired:
                        break
                except Exception as e:
                    logging.debug("Transient error polling paired devices during pairing: %s", e)
                time.sleep(0.5)

            if discoverer_paired and target_paired:
                # Grant permissions on target once target has registered the bond
                permissions_granted = False
                for grant_try in range(3):
                    try:
                        self.target.mbs.btGrantPermissions(discoverer_address)
                        permissions_granted = True
                        break
                    except Exception as e:
                        logging.warning("btGrantPermissions attempt %d warning: %s", grant_try + 1, e)
                        time.sleep(1)
                if not permissions_granted:
                    logging.error("Failed to grant Bluetooth permissions on target after 3 attempts on attempt %d.", attempt)
                    time.sleep(2)
                    continue
                try:
                    self.allow_permissions_after_pairing()
                except Exception as e:
                    logging.warning("allow_permissions_after_pairing warning: %s", e)
                logging.info("BT pairing completed.")
                return

            logging.warning(
                "Target device '%s' not bilaterally paired (discoverer_paired=%s, target_paired=%s) after attempt %d.",
                target_address, discoverer_paired, target_paired, attempt)
            time.sleep(2)
        raise Exception('BT pairing failed due to target device not paired after 5 attempts.')

    def allow_permissions_after_pairing(self):
        self.press_allow_on_phone()
        time.sleep(10)
        self.handle_assistant_pop_up()

    def unpair(self):
        logging.info("Unpairing devices")
        self.unpair_all_known_devices()
        if not self.wait_for_full_unbond():
            logging.warning("Full bilateral unbond did not complete during unpair.")

    def press_allow_on_phone(self):
        """ Repeatedly presses "Allow" on prompts until no more prompts appear"""
        logging.info('Attempting to press ALLOW')
        while (self.target.mbs.hasUIElementWithText(ALLOW_TEXT)):
            self.target.mbs.clickUIElementWithText(ALLOW_TEXT)
            logging.info('ALLOW pressed!')
            time.sleep(TIME_FOR_PROMPT_TO_LOAD)

    def bt_disable(self):
        """Disable Bluetooth on a device."""
        target_addr = self.target_addr or self.target.mbs.btGetAddress()
        self.discoverer.mbs.btUnpairDevice(target_addr)
        self.discoverer.mbs.btDisable()
        self.target.mbs.btDisable()

    def click_on_use_bluetooth_toggle(self):
        logging.info('Click on Use Bluetooth toggle on HU')
        self.discoverer.mbs.clickOnBluetoothToggle()

    def enable_bt_logs(self):
        logging.info('Enable bluetooth logs')
        self.media_utils.execute_shell_on_hu_device(constants.BLUETOOTH_TAG)
        self.media_utils.execute_shell_on_hu_device(constants.BLUETOOTH_NOOPERABLE)
        self.media_utils.execute_shell_on_hu_device(constants.BLUETOOTH_BTSNOOP_DEFAULT_MODE)

    def check_device_pairing_state(self):
        logging.info('Checking the bt pairing status')
        self.unpair()

    def is_target_device_screen_on(self):
        logging.info('Checking the target screen state')
        return 'Awake' in self.media_utils.execute_shell_on_device(constants.DUMPSYS_POWER).decode('utf8')

    def wakeup_target_device_screen(self):
        if not self.is_target_device_screen_on():
            logging.info('Target screen is off, waking it up')
            self.media_utils.execute_shell_on_device(constants.KEYCODE_WAKEUP)
            self.media_utils.execute_shell_on_device(constants.DISMISS_KEYGUARD)

    def connect_profiles(self):
        logging.info('Connecting Bluetooth profiles.')
        target_address = self.target.mbs.btGetAddress()
        logging.info(f'Target device address: {target_address}')
        self.discoverer.mbs.btConnectProfiles(target_address)
        logging.info('Successfully initiated connection of Bluetooth profiles.')

    def disconnect_profiles(self):
        logging.info('Disconnecting Bluetooth profiles.')
        target_address = self.target.mbs.btGetAddress()
        logging.info(f'Target device address: {target_address}')
        self.discoverer.mbs.btDisconnectProfiles(target_address)
        logging.info('Successfully initiated disconnection of Bluetooth profiles.')
