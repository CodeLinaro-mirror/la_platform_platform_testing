"""Bluetooth ThreeDeviceTestBed Base Test

This test class serves as a base class for tests which needs three devices
"""

import logging

from bluetooth_test import bluetooth_base_test
from mobly.controllers import android_device
from utilities import bt_utils
from utilities import spectatio_utils
from utilities.main_utils import common_main
from utilities import screen_recorder


class BluetoothSMSBaseTest(bluetooth_base_test.BluetoothBaseTest):

  def setup_class(self):
    # Registering android_device controller module and declaring the three devices.
    self.ads = self.register_controller(android_device, min_number=3)

    # The dicoverers is the car head unit.
    self.discoverer = android_device.get_device(self.ads, label='auto')
    self.discoverer.debug_tag = 'discoverer'
    self.discoverer.load_snippet('mbs', android_device.MBS_PACKAGE)

    # The phone device used to connect to the car.
    self.target = android_device.get_device(self.ads, label='phone')
    self.target.debug_tag = 'target'
    self.target.load_snippet('mbs', android_device.MBS_PACKAGE)

    # The extra phone device used to perform actions (make calls, send SMS).
    self.phone_notpaired = android_device.get_device(
        self.ads,
        label='phone_notpaired',
    )
    self.phone_notpaired.debug_tag = 'phone_notpaired'
    self.phone_notpaired.load_snippet('mbs', android_device.MBS_PACKAGE)

    self.call_utils = spectatio_utils.CallUtils(self.discoverer)
    self.bt_utils = bt_utils.BTUtils(self.discoverer, self.target)

    logging.info('Registering Mobly ScreenRecorder service on HU, Target and phone_notpaired')
    recorder_configs = screen_recorder.Configs(prefix=self.__class__.__name__)
    self.discoverer.services.register('screen_recorder', screen_recorder.ScreenRecorder, recorder_configs)
    self.target.services.register('screen_recorder', screen_recorder.ScreenRecorder, recorder_configs)
    self.phone_notpaired.services.register('screen_recorder', screen_recorder.ScreenRecorder, recorder_configs)

    self.call_utils.press_phone_home_icon_using_adb_command(
        self.phone_notpaired
    )

  def hu_recording_handler(self):
    super().hu_recording_handler()
    logging.info("Stopping the screen recording on phone_notpaired")
    self.phone_notpaired.services.screen_recorder.stop()

  def enable_recording(self):
    super().enable_recording()
    logging.info("Enabling video recording for phone_notpaired")
    self.phone_notpaired.services.screen_recorder.start()
    logging.info("Video recording started on phone_notpaired")

if __name__ == '__main__':
  common_main()
