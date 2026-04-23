import logging
import re
from mobly import asserts
from sdv_test_fw.device import sdv_device
from sdv_test_fw.device import sdv_property
from sdv_test_fw.verification import polling


class DtPublisherDiceAuthCommon:

    PATH_UDS_PUBS = "/vvmtruststore/uds_pubs"
    GET_UDS_PUBS_HASH_CMD = f"sha256sum {PATH_UDS_PUBS}"

    DT_PUBLISHER_CMD = "sdv_dt_mw_publisher_rs"
    DT_PUBLISHER_TAG = "dt_publisher"
    DT_PUBLISHER_LOG_TAG = "dt_mw_publisher:"
    APP_PACKAGE_NAME = "com.android.testapp.sdvcarmonitor"
    APP_ACTIVITY = f"{APP_PACKAGE_NAME}/.MainActivity"

    OPEN_APP_CMD = f"am start {APP_ACTIVITY}"

    APP_LOG_TAG = "SdvCarMonitorTestApp:"

    KILL_PUBLISHER_CMD = f"killall {DT_PUBLISHER_CMD}"
    CLOSE_APP_CMD = f"am force-stop {APP_PACKAGE_NAME}"

    EXPECTED_DT_PUBLISHER_LOGS = [
        "dt_mw_publisher: main: Published message: TirePressure",
        "dt_mw_publisher: main: Published message: MirrorPositionAdjust",
    ]

    EXPECTED_CAR_MONITOR_APP_LOGS_REGEX = [
        r"SdvCarMonitorTestApp: Message received: Mirror adjust = AXIS_",
        r"SdvCarMonitorTestApp: Message received: tire pressure = \d+",
        r"location:\s*FRONT_[A-Z]+",
        r"location:\s*REAR_[A-Z]+",
        r"intensity:\s*[0-9.]+",
    ]

    def get_uds_pubs_truststore_hash(self, device: sdv_device.SdvDevice) -> str:
        output = device.adb().execute_shell_command(self.GET_UDS_PUBS_HASH_CMD)
        return str(output).strip().split()[0]

    def verify_publisher_broadcasts_messages(self):
        self.core_device.adb().log().info(
            "Starting Publisher on Core VM"
            f" ({self.core_device.info.instance_name})..."
        )
        self.core_device.adb().execute_shell_command_in_subprocess(
            self.DT_PUBLISHER_TAG, self.DT_PUBLISHER_CMD
        )
        self.core_device.adb().log().info(
            "Verifying publisher is broadcasting data..."
        )
        for expected_log in self.EXPECTED_DT_PUBLISHER_LOGS:
            polling.wait_and_verify_expected_logs(
                sdv_device=self.core_device.adb(),
                grep_text=self.DT_PUBLISHER_LOG_TAG,
                expected_result=expected_log,
                assert_msg=(
                    "Publisher failed to broadcast expected message:"
                    f" {expected_log}"
                ),
            )

    def verify_monitor_app_receives_and_parses_messages(self):
        """Starts the IVI app, waits for readiness, starts publisher, and verifies payloads."""
        # 1. Start Monitor App on IVI
        self.ivi_device.adb().log().info(
            "Starting Monitor App on IVI VM"
            f" ({self.ivi_device.info.instance_name})..."
        )
        self.ivi_device.adb().execute_shell_command(self.OPEN_APP_CMD)

        # 2. Wait for App Ready
        self.ivi_device.adb().log().info(
            "Waiting for App to enter its network polling state..."
        )
        polling.wait_and_verify_expected_logs(
            sdv_device=self.ivi_device.adb(),
            grep_text=self.APP_LOG_TAG,
            expected_result="Client stub is null",
            assert_msg="App did not reach the network polling state.",
        )

        # 3. Start Publisher on Core
        self.core_device.adb().log().info(
            "Starting Publisher on Core VM"
            f" ({self.core_device.info.instance_name})..."
        )
        self.core_device.adb().execute_shell_command_in_subprocess(
            self.DT_PUBLISHER_TAG, self.DT_PUBLISHER_CMD
        )

        # 4. Verify IVI App logs
        self.ivi_device.adb().log().info(
            "Verifying monitor app received all expected messages and"
            " payloads..."
        )
        for expected_log in self.EXPECTED_CAR_MONITOR_APP_LOGS_REGEX:
            polling.wait_and_verify_expected_logs(
                sdv_device=self.ivi_device.adb(),
                grep_text=self.APP_LOG_TAG,
                expected_result=expected_log,
                assert_msg=(
                    "Failed to find expected monitor app payload:"
                    f" {expected_log}"
                ),
            )

    def teardown_components(self):
        self.core_device.adb().terminate_subprocess(self.DT_PUBLISHER_TAG)
        self.ivi_device.adb().execute_shell_command(
            self.CLOSE_APP_CMD, raise_exception=False
        )
