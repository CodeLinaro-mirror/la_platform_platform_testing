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
from dt_publisher_dice_auth_common import DtPublisherDiceAuthCommon
from mobly import asserts
from sdv_test_fw.device import sdv_property
from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvSampleDtPublisherDiceAuthUdsCertTest(
    sdv_base_test.SdvBaseTestClass, DtPublisherDiceAuthCommon
):

    def setup_class(self):
        super().setup_class()
        # Note: This test expects the setup to be configured with device1 as the
        # IVI VM and device2 as the Core VM based on the startup configuration.
        self.ivi_device = self.get_device("device1")
        self.core_device = self.get_device("device2")

    def test_uds_certs_is_used(self):
        """Verifies that Factory Trust does not match the truststore, enforcing UDS."""
        factory_trust_prop_ivi_device = self.ivi_device.adb().prop.get(
            sdv_property.SdvDeviceProperty.VVMFACTORYTRUST
        )
        uds_pubs_hash_ivi_device = self.get_uds_pubs_truststore_hash(
            self.ivi_device
        )
        factory_trust_prop_core_device = self.core_device.adb().prop.get(
            sdv_property.SdvDeviceProperty.VVMFACTORYTRUST
        )
        uds_pubs_hash_core_device = self.get_uds_pubs_truststore_hash(
            self.core_device
        )

        asserts.assert_not_equal(
            factory_trust_prop_ivi_device,
            uds_pubs_hash_ivi_device,
            msg=(
                f"The property ({factory_trust_prop_ivi_device}) matches"
                f" {uds_pubs_hash_ivi_device}. The system is still using"
                " Factory Trust!"
            ),
        )
        asserts.assert_not_equal(
            factory_trust_prop_core_device,
            uds_pubs_hash_core_device,
            msg=(
                f"The property ({factory_trust_prop_core_device}) matches"
                f" {uds_pubs_hash_core_device}. The system is still using"
                " Factory Trust!"
            ),
        )

    def test_publisher_broadcasts_messages(self):
        logging.info("Starting publisher and verifying broadcast logs...")
        self.verify_publisher_broadcasts_messages()

    def test_monitor_app_receives_and_parses_messages(self):
        logging.info(
            "Starting components to verify message receipt and parsing..."
        )
        self.verify_monitor_app_receives_and_parses_messages()

    def teardown_test(self):
        self.teardown_components()

        self.clear_all_devices()
        super().teardown_test()


if __name__ == "__main__":
    sdv_test_runner.run()
