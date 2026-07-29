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

"""SDV VHAL Proxy SDV Publisher IVI Subscriber Test"""

import logging
import re
import time

from sdv_test_fw.test_execution import sdv_base_test, sdv_test_runner


class SdvVhalProxySdvPublisherIviSubscriberTest(sdv_base_test.SdvBaseTestClass):
    """Test class for VHAL proxy publisher-subscriber communication."""

    SDV_TIRE_PRESSURE_CMD = 'sdv_tire_pressure'
    SDV_PARKING_BRAKE_CMD = 'sdv_parking_brake_state'

    def setup_class(self):
        """Initializes device objects."""
        super().setup_class()
        # device1 is the IVI VM, device2 is the SDV Core VM.
        self.ivi_vm_device = self.get_device('device1').adb()
        self.core_vm_device = self.get_device('device2').adb()

    def setup_test(self):
        super().setup_test()

    def _get_property_values(self, property_name):
        """Executes a get-property-value command and extracts the parsed values.

        Returns a list of values, e.g., ['FALSE'] or ['233.1343 KILOPASCAL',
        ...]
        """
        cmd = f'cmd car_service get-property-value {property_name}'
        output = self.ivi_vm_device.execute_shell_command(cmd)
        if not output:
            return []

        # Extract target values based on the regex
        # Matches "Value: TRUE}" -> extracts "TRUE"
        # Matches "Value: 233.1343 KILOPASCAL}" -> extracts "233.1343 KILOPASCAL"
        matches = re.findall(r'Value:\s*([^}]+)', str(output))
        return matches

    def _wait_for_property_change(
        self, property_name, initial_values, timeout=60
    ):
        """Polls a VHAL property using adb shell and waits for the extracted value(s)

        to change from the provided initial_values.
        """
        start_time = time.time()

        while time.time() - start_time < timeout:
            current_values = self._get_property_values(property_name)

            if current_values:
                # If we didn't have initial values (e.g. service wasn't ready before),
                # we just capture the first valid ones we see.
                if not initial_values:
                    initial_values = current_values
                    logging.info(
                        f"Initial values for '{property_name}':"
                        f' {initial_values}'
                    )
                elif current_values != initial_values:
                    logging.info(
                        f"Values changed for '{property_name}'! "
                        f'Old: {initial_values} -> New: {current_values}'
                    )
                    return True

            # Wait 1 second before querying again
            time.sleep(1)

        return False

    def test_sdv_publisher_ivi_subscriber(self):
        """Verifies that a VHAL property publisher on an SDV Core VM can

        successfully send events to a subscriber on an IVI VM through the
        VHAL proxy.
        """
        # Capture the initial state before starting the publisher
        initial_values = self._get_property_values('TIRE_PRESSURE')
        logging.info(
            "Initial values for 'TIRE_PRESSURE' before publisher:"
            f' {initial_values}'
        )

        # Start the mock tire pressure service on the SDV Core VM in the
        # background.
        self.core_vm_device.execute_shell_command_in_subprocess(
            self.SDV_TIRE_PRESSURE_CMD, self.SDV_TIRE_PRESSURE_CMD
        )

        # Poll and verify that the TIRE_PRESSURE property values change on the IVI VM
        changed = self._wait_for_property_change(
            'TIRE_PRESSURE', initial_values, timeout=60
        )
        assert changed, (
            'TIRE_PRESSURE values did not change on the IVI VM within the'
            ' timeout.'
        )

    def test_sdv_publisher_ivi_subscriber_parking_brake(self):
        """Verifies that a VHAL property publisher on an SDV Core VM can

        successfully send events to a subscriber on an IVI VM through the
        VHAL proxy for parking brake state.
        """
        # Capture the initial state before starting the publisher
        initial_values = self._get_property_values('PARKING_BRAKE_ON')
        logging.info(
            "Initial values for 'PARKING_BRAKE_ON' before publisher:"
            f' {initial_values}'
        )

        # Start the mock parking brake state service on the SDV Core VM in the
        # background.
        self.core_vm_device.execute_shell_command_in_subprocess(
            self.SDV_PARKING_BRAKE_CMD, self.SDV_PARKING_BRAKE_CMD
        )

        # Poll and verify that the PARKING_BRAKE_ON value toggles on the IVI VM
        changed = self._wait_for_property_change(
            'PARKING_BRAKE_ON', initial_values, timeout=60
        )
        assert changed, (
            'PARKING_BRAKE_ON value did not toggle on the IVI VM within the'
            ' timeout.'
        )


if __name__ == '__main__':
    # Start Test Execution Using SDV Test Framework ( STF )
    sdv_test_runner.run()
