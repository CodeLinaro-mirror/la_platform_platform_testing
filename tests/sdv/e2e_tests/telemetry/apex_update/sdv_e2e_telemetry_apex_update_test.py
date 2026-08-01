from datetime import timedelta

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

"""SDV Telemetry APEX Update Test"""

from pathlib import Path
from time import sleep, time
from typing import Any

from mobly import asserts
from sdv_telemetry_test_execution import expects, telemetry_base_test
from sdv_telemetry_test_execution.telemetry_utils import parse_descriptor_protos, shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_test_runner
from update_manager_client import UpdateManagerClient


class SdvE2ETelemetryApexUpdateTest(
    telemetry_base_test.SdvTelemetryBaseTestClass
):
    APEX_NAME = 'com.android.sdv.sample.apex.provider'
    APEX_NAME_V2 = f'{APEX_NAME}.v2'

    METRICS_CONFIG_UUID = 'aa27883c-96a5-4a67-adad-d15e00c0f12a'
    DT_METRICS_CONFIG_REPORT_NAME = 'dt_tire_pressure'
    RPC_METRICS_CONFIG_REPORT_NAME = 'rpc_tire_pressure'

    # For some reason, this path cannot be in `/data/local/tmp`, because that
    # produces an error when trying to prepare the APEX:
    #
    # Failed to verify signature of
    # /data/local/tmp/com.android.sdv.sample.apex.provider.v2.apex: Permission
    # denied (os error 13)
    APEX_V2_PATH = Path(f'/data/local/{APEX_NAME_V2}.apex')
    _METRICS_CONFIG_FILE_NAME = 'apex_update_metrics_config.textproto'

    def get_apex_version_number(
        self, update_manager_client: UpdateManagerClient
    ) -> int:
        active_apex_file_path = update_manager_client.adb.execute_shell_command(
            shlex_join(['find', '/apex', '-name', f'{self.APEX_NAME}@*'])
        )
        return int(active_apex_file_path.rsplit('@', 1)[-1])

    def assert_update_manager_status(
        self, update_manager_client: UpdateManagerClient, expected_status: str
    ) -> None:
        status_text = update_manager_client.status()
        asserts.assert_in(expected_status, status_text)

    def run_metrics_config(self, sdv_device: sdv_device.SdvDevice) -> None:
        simulation_result = self.run_simulation(
            device=sdv_device,
            simulation_time=timedelta(seconds=15),
            metrics_config_file_names=[self._METRICS_CONFIG_FILE_NAME],
            descriptor_protos=self.descriptor_protos,
        )

        for report_name in [
            self.DT_METRICS_CONFIG_REPORT_NAME,
            self.RPC_METRICS_CONFIG_REPORT_NAME,
        ]:
            reports = simulation_result.get_reports(
                self.METRICS_CONFIG_UUID, report_name
            )
            asserts.assert_greater(
                len(reports),
                0,
                f'No {report_name} reports were generated',
            )
            expects.expect_true(
                any(
                    report.payload.HasField('tire_pressure_fl')
                    for report in reports.values()
                ),
                'Expected at least one report to contain tire_pressure_fl'
                ' field',
            )

    def get_apex_pids(self, adb: Any, timeout: int) -> list[int]:
        """Returns list of process IDs for the provider APEX service, or [] if not running."""
        deadline = time() + timeout
        while time() < deadline:
            try:
                output = adb.execute_shell_command(
                    shlex_join(['pgrep', '-f', f'{self.APEX_NAME}.Provider'])
                )
                if output and output.strip():
                    return [int(pid) for pid in output.strip().split()]
            except Exception:
                pass
            sleep(0.5)
        return []

    def wait_for_apex_to_be_running(
        self, adb: Any, timeout: int = 30
    ) -> list[int]:
        """Waits until the provider APEX service process is running on the device."""
        pids = self.get_apex_pids(adb, timeout=timeout)
        if not pids:
            asserts.fail(
                f'Service {self.APEX_NAME}.Provider did not start within'
                f' {timeout}s.'
            )
        return pids

    def kill_apex_if_it_is_running(
        self, sdv_device: sdv_device.SdvDevice
    ) -> None:
        pids = self.get_apex_pids(sdv_device.adb(), timeout=10)
        if not pids:
            # Apex still not running, all good.
            return

        for pid in pids:
            try:
                sdv_device.adb().execute_shell_command(
                    shlex_join(['kill', '-9', str(pid)])
                )
            except Exception:
                pass

        # Ensure the process is completely terminated before proceeding.
        for _ in range(20):
            try:
                sdv_device.adb().execute_shell_command(
                    shlex_join(['pgrep', '-f', f'{self.APEX_NAME}.Provider'])
                )
                sleep(0.5)
            except Exception:
                # pgrep returns non-zero when no matching process is found.
                break

        # Ensure that the device is rebooted after the test finishes, so that
        # the service is running again for follow-up tests.
        self.add_cleanup(lambda: sdv_device.adb().reboot_device())

    def update_apex_and_reboot(
        self, update_manager_client: UpdateManagerClient
    ) -> None:
        update_manager_client.prepare_service_bundle_update(
            [self.APEX_V2_PATH], 1
        )
        self.assert_update_manager_status(
            update_manager_client, 'PREPARE_COMPLETE'
        )

        update_manager_client.activate()
        self.assert_update_manager_status(
            update_manager_client, 'ACTIVATE_PRE_REBOOT_COMPLETE'
        )

        update_manager_client.adb.reboot_device()
        self.assert_update_manager_status(
            update_manager_client, 'ACTIVATE_POST_REBOOT_COMPLETE'
        )

        # Revert the update on test teardown.
        def cleanup():
            update_manager_client.rollback()
            update_manager_client.adb.reboot_device()

            asserts.assert_equal(
                self.get_apex_version_number(update_manager_client), 1
            )
            self.assert_update_manager_status(update_manager_client, 'READY')

        self.add_cleanup(cleanup)

    def run_test(
        self,
        update_manager_client: UpdateManagerClient,
        kill_apex_device: sdv_device.SdvDevice,
    ) -> None:
        asserts.assert_equal(
            self.get_apex_version_number(update_manager_client), 1
        )

        # The Telemetry service does currently not support subscribing to a
        # service that runs on two VMs at the same time. Therefore, we kill the
        # service running on one of the VMs before running the metrics config.
        self.kill_apex_if_it_is_running(kill_apex_device)
        self.wait_for_apex_to_be_running(update_manager_client.adb)
        # The metrics config is always run on the main device.
        self.run_metrics_config(self.sdv_device1)

        self.update_apex_and_reboot(update_manager_client)

        asserts.assert_equal(
            self.get_apex_version_number(update_manager_client), 2
        )

        # Updating and rebooting may trigger the orchestrator to start the
        # killed apex again.
        self.kill_apex_if_it_is_running(kill_apex_device)
        self.wait_for_apex_to_be_running(update_manager_client.adb)
        # The metrics config is always run on the main device.
        self.run_metrics_config(self.sdv_device1)

    def setup_class(self):
        super().setup_class()

        self.sdv_device1 = self.get_device('device1')

        self.original_authz_enable1 = self.sdv_device1.adb().prop.get(
            SdvDeviceProperty.AUTHZ_ENABLE
        )
        self.sdv_device1.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, 'permissions_only'
        )

        self.sdv_device1.adb().root_device()

        self.sdv_device2 = self.get_device('device2')

        self.original_authz_enable2 = self.sdv_device2.adb().prop.get(
            SdvDeviceProperty.AUTHZ_ENABLE
        )
        self.sdv_device2.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, 'permissions_only'
        )

        self.sdv_device2.adb().root_device()

        self.update_manager_client1 = UpdateManagerClient(
            self.sdv_device1.adb()
        )
        self.update_manager_client2 = UpdateManagerClient(
            self.sdv_device2.adb()
        )

        self.descriptor_protos = parse_descriptor_protos(
            Path(self._METRICS_CONFIG_FILE_NAME)
        )

    def teardown_class(self):
        # Custom teardown here
        self.sdv_device1.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, self.original_authz_enable1
        )
        self.sdv_device2.adb().prop.set(
            SdvDeviceProperty.AUTHZ_ENABLE, self.original_authz_enable2
        )
        super().teardown_class()

    def setup_test(self):
        super().setup_test()

        # If a test is unexpectedly interrupted, Simulator may not remove
        # metrics configs located in configs directory. In this case, running
        # the next test will read the existing config from disk at Telemetry
        # Service initialization, while the same config will also be added by
        # the test itself leading to duplicate config UUIDs error.
        #
        # We manually clean up configs directory and restart Telemetry Service
        # for each test to avoid that.

        for device in (self.sdv_device1, self.sdv_device2):
            num_configs = device.adb().execute_shell_command(
                'rm -vf /data/telemetry/*active_configs/* | wc -l'
            )
            if int(num_configs) != 0:
                device.adb().log().info(
                    f'Removed {num_configs} configs from /data/telemetry/, '
                    'rebooting the device to restart Telemetry Service'
                )
                device.adb().reboot_device()

    def teardown_test(self):
        # Custom teardown here
        super().teardown_test()

    def test_subscribe_to_apex_publisher_on_same_vm_before_and_after_update(
        self,
    ):
        self.run_test(self.update_manager_client1, self.sdv_device2)

    def test_subscribe_to_apex_publisher_on_other_vm_before_and_after_update(
        self,
    ):
        self.run_test(self.update_manager_client2, self.sdv_device1)


if __name__ == '__main__':
    sdv_test_runner.run()
