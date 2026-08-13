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

import unittest
from unittest import mock

from mockers import device_mockers
from sdv_test_fw.device import sdv_info
from sdv_test_fw.device import sdv_property


class SdvDeviceTagTests(unittest.TestCase):

    def test_build_device_tag(self):
        self.assertEqual(sdv_info.build_device_tag(1), "device1")
        self.assertEqual(sdv_info.build_device_tag(2), "device2")
        self.assertEqual(sdv_info.build_device_tag(3), "device3")


class SdvTargetTests(unittest.TestCase):

    def test_core_from_flavor(self):
        for device_flavor in ["prefix_core_suffix", "prefix_core-suffix"]:
            with self.subTest(flavor=device_flavor):
                result = sdv_info.SdvTarget.from_flavor(device_flavor)
                self.assertEqual(result, sdv_info.SdvTarget.CORE)

    def test_ivi_from_flavor(self):
        for device_flavor in ["prefix_ivi_suffix", "prefix_ivi-suffix"]:
            with self.subTest(flavor=device_flavor):
                result = sdv_info.SdvTarget.from_flavor(device_flavor)
                self.assertEqual(result, sdv_info.SdvTarget.IVI)

    def test_media_from_flavor(self):
        for device_flavor in ["prefix_media_suffix", "prefix_media-suffix"]:
            with self.subTest(flavor=device_flavor):
                result = sdv_info.SdvTarget.from_flavor(device_flavor)
                self.assertEqual(result, sdv_info.SdvTarget.MEDIA)

    def test_auto_sdv_from_flavor(self):
        for device_flavor in [
            "prefix_auto_sdv_suffix",
            "prefix_auto_sdv-suffix",
        ]:
            with self.subTest(flavor=device_flavor):
                result = sdv_info.SdvTarget.from_flavor(device_flavor)
                self.assertEqual(result, sdv_info.SdvTarget.AUTO_SDV)


class SdvVmTests(unittest.TestCase):

    def test_cf_from_hw_lab_when_empty(self):
        result = sdv_info.SdvVm.from_hw_lab("")
        self.assertEqual(result, sdv_info.SdvVm.CF)

    def test_cf_from_hw_lab_when_false(self):
        result = sdv_info.SdvVm.from_hw_lab("false")
        self.assertEqual(result, sdv_info.SdvVm.CF)

    def test_hw_from_hw_lab(self):
        result = sdv_info.SdvVm.from_hw_lab("true")
        self.assertEqual(result, sdv_info.SdvVm.HW)


class SdvInfoProperties(unittest.TestCase):
    DEFAULT_TARGET = sdv_info.SdvTarget.CORE
    DEFAULT_VM = sdv_info.SdvVm.CF

    def setUp(self):
        super().setUp()
        sdv_adb_mock = device_mockers.MockSdvAdb()
        self.info = sdv_info.SdvInfo(sdv_adb_mock)
        self.set_info_members()

    def set_info_members(self, target=DEFAULT_TARGET, vm=DEFAULT_VM):
        self.info._target = target
        self.info._vm = vm

    def test_ip(self):
        self.info.serial = "192.168.1.100:5555"
        self.assertEqual(self.info.ip, "192.168.1.100")

    def test_port(self):
        self.info.serial = "192.168.1.100:5555"
        self.assertEqual(self.info.port, "5555")

    def test_instance_number(self):
        self.assertEqual(self.info.instance_number, 1)

    def test_device_tag_when_cf(self):
        self.set_info_members(vm=sdv_info.SdvVm.CF)
        self.info.instance_name = "instance1"
        self.assertEqual(self.info.device_tag, "device1")

        self.info.instance_name = "instance2"
        self.assertEqual(self.info.device_tag, "device2")

        self.info.instance_name = "instance3"
        self.assertEqual(self.info.device_tag, "device3")

    def test_device_tag_when_hw(self):
        self.set_info_members(vm=sdv_info.SdvVm.HW)
        self.info.instance_name = "instance1"
        self.assertEqual(self.info.device_tag, "device1")

        self.info.instance_name = "instance3"
        self.assertEqual(self.info.device_tag, "device2")

    @mock.patch("logging.error")
    def test_instance_number_invalid(self, mock_logging_error):
        self.info.instance_name = "invalid"
        with self.assertRaises(sdv_info.SdvDeviceInfoError):
            _ = self.info.instance_number

        mock_logging_error.assert_called()

    def test_default_local_config_name_for_core(self):
        self.set_info_members(target=sdv_info.SdvTarget.CORE)
        self.info.instance_name = "instance1"
        self.assertEqual(
            self.info.default_local_config_name, "sdv_core_instance1"
        )

    def test_default_local_config_name_for_ivi(self):
        self.set_info_members(target=sdv_info.SdvTarget.IVI)
        self.info.instance_name = "instance2"
        self.assertEqual(
            self.info.default_local_config_name, "sdv_ivi_instance2"
        )

    def test_default_local_config_name_for_media(self):
        self.set_info_members(target=sdv_info.SdvTarget.MEDIA)
        self.info.instance_name = "instance3"
        self.assertEqual(
            self.info.default_local_config_name, "sdv_media_instance3"
        )

    def test_default_local_config_name_for_auto_sdv(self):
        self.set_info_members(target=sdv_info.SdvTarget.AUTO_SDV)
        self.info.instance_name = "instance4"
        self.assertEqual(
            self.info.default_local_config_name, "sdv_ivi_instance4"
        )

    def test_when_vm_is_cf(self):
        self.set_info_members(vm=sdv_info.SdvVm.CF)

        self.assertTrue(self.info.is_cuttlefish, "Should be True for a CF VM.")
        self.assertFalse(self.info.is_hardware, "Should be False for a CF VM.")

    def test_when_vm_is_hw(self):
        self.set_info_members(vm=sdv_info.SdvVm.HW)

        self.assertTrue(
            self.info.is_hardware, "Should be True for a Hardware VM."
        )
        self.assertFalse(
            self.info.is_cuttlefish, "Should be False for a Hardware VM."
        )

    def test_when_target_is_core(self):
        self.set_info_members(target=sdv_info.SdvTarget.CORE)

        self.assertTrue(self.info.is_core, "Should be True for a core target.")
        self.assertTrue(self.info.is_sdv, "Should be True for a core target.")
        self.assertFalse(self.info.is_ivi, "Should be False for a core target.")
        self.assertFalse(
            self.info.is_media, "Should be False for a core target."
        )

    def test_when_target_is_ivi(self):
        self.set_info_members(target=sdv_info.SdvTarget.IVI)

        self.assertTrue(self.info.is_ivi, "Should be True for an IVI target.")
        self.assertFalse(self.info.is_sdv, "Should be False for an IVI target.")
        self.assertFalse(
            self.info.is_core, "Should be False for an IVI target."
        )
        self.assertFalse(
            self.info.is_media, "Should be False for an IVI target."
        )

    def test_when_target_is_media(self):
        self.set_info_members(target=sdv_info.SdvTarget.MEDIA)

        self.assertTrue(
            self.info.is_media, "Should be True for a media target."
        )
        self.assertTrue(self.info.is_sdv, "Should be True for a media target.")
        self.assertFalse(
            self.info.is_ivi, "Should be False for a media target."
        )
        self.assertFalse(
            self.info.is_core, "Should be False for a media target."
        )

    def test_when_target_is_auto_sdv(self):
        self.set_info_members(target=sdv_info.SdvTarget.AUTO_SDV)

        self.assertTrue(
            self.info.is_ivi, "Should be True for an AUTO_SDV target."
        )
        self.assertFalse(
            self.info.is_sdv, "Should be False for an AUTO_SDV target."
        )
        self.assertFalse(
            self.info.is_core, "Should be False for an AUTO_SDV target."
        )
        self.assertFalse(
            self.info.is_media, "Should be False for an AUTO_SDV target."
        )

    @mock.patch.object(
        sdv_info.SdvInfo, "device_tag", new_callable=mock.PropertyMock
    )
    def test_qvm_guest_name_core_device1(self, mock_device_tag):
        mock_device_tag.return_value = "device1"
        self.set_info_members(
            target=sdv_info.SdvTarget.CORE, vm=sdv_info.SdvVm.HW
        )
        self.assertEqual(self.info.qvm_guest_name, sdv_info.QVM_CORE_1)

    @mock.patch.object(
        sdv_info.SdvInfo, "device_tag", new_callable=mock.PropertyMock
    )
    def test_qvm_guest_name_core_device2(self, mock_device_tag):
        mock_device_tag.return_value = "device2"
        self.set_info_members(
            target=sdv_info.SdvTarget.CORE, vm=sdv_info.SdvVm.HW
        )
        self.assertEqual(self.info.qvm_guest_name, sdv_info.QVM_CORE_2)

    def test_qvm_guest_name_raises_error_if_not_hardware(self):
        self.set_info_members(
            target=sdv_info.SdvTarget.CORE, vm=sdv_info.SdvVm.CF
        )
        with self.assertRaises(sdv_info.SdvDeviceInfoError):
            _ = self.info.qvm_guest_name

    def test_qvm_guest_name_raises_error_if_not_core(self):
        self.set_info_members(
            target=sdv_info.SdvTarget.IVI, vm=sdv_info.SdvVm.HW
        )
        with self.assertRaises(sdv_info.SdvDeviceInfoError):
            _ = self.info.qvm_guest_name


if __name__ == "__main__":
    unittest.main()
