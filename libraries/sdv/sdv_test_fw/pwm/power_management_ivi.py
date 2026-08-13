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

from sdv_test_fw.device import sdv_adb
from sdv_test_fw.device import sdv_info
from sdv_test_fw.dhi import device_host_interaction
from sdv_test_fw.pwm import power_management
from sdv_test_fw.verification import polling


class PowerManagementIvi(power_management.PowerManagement):
    """Power Management implementation for IVI targets."""

    CAR_SERVICE_POWER_STATE = "cmd car_service {action}"

    # Note: --simulate forces CPMS into a holding pattern without invoking the
    # actual hardware kernel sleep. This allows us to safely test the PREPARE
    # and CANCEL states cleanly in the framework. If --simulate is ever removed,
    # CPMS will automatically commit the sleep and resume operations natively,
    # meaning both prepare_to_suspend_to_ram() and cancel() will need to be
    # entirely redesigned.
    ACTION_RAM_SUSPEND_SIMULATE = "suspend --simulate"
    ACTION_RAM_RESUME = "resume"

    COMMIT_SUSPEND_CMD = "echo mem > /sys/power/state"
    COMMIT_SUSPEND_SUBPROCESS_NAME = "commit_suspend_to_ram"

    # We use the -t flag to filter for messages emitted after the specified
    # timestamp to ensure we do not match stale logs from previous executions.
    CAR_POWER_LOGCAT_FILTER = "-t '{timestamp}' -s CarPowerManagementService"

    # Expected CPMS log format for modern AOSP
    SHUTDOWN_PREPARE_LOG = "newState=SHUTDOWN_PREPARE"
    SUSPEND_READY_LOG = "newState=SUSPEND"
    RESUME_SUCCESS_LOG = "newState=ON"
    RESUME_READY_LOG = "The current power policy is system_power_policy_all_on"

    def __init__(
        self,
        dhi: device_host_interaction.DeviceHostInteraction,
        adb: sdv_adb.SdvAdb,
        device_info: sdv_info.SdvInfo,
    ) -> None:
        super().__init__(dhi, adb, device_info)

    @property
    def implementation_info(self) -> str:
        """String with information about the implementation class."""
        return "PowerManagementIvi"

    # --------------------------------------------------------------------------
    # Base Overrides
    # --------------------------------------------------------------------------

    def cancel(self) -> None:
        # The framework only supports RAM suspension.
        # TODO(b/525021182) Add cancellation for power-off preparation.
        # TODO(b/525021559) Add cancellation for disk suspension preparation.
        if self._status != power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND:
            raise power_management.PowerManagementError(
                "PWM is not in the prepared state, so it cannot be cancelled. "
                f"Current status: {self._status.name}"
            )

        self.log.info("Canceling power management preparation.")

        # Note: This logic heavily relies on the fact that --simulate was used
        # during the prepare phase. By sending the resume command, we force CPMS
        # to manually abort the simulated sleep holding pattern. If --simulate is
        # ever removed from prepare(), this cancel logic will no longer work and
        # must be updated.
        self._adb.execute_shell_command(
            self.CAR_SERVICE_POWER_STATE.format(action=self.ACTION_RAM_RESUME)
        )

        self.log.info("Verifying cancellation via logcat.")
        polling.wait_and_verify_expected_logs(
            self._adb,
            self.RESUME_SUCCESS_LOG,
            logcat_args=self.CAR_POWER_LOGCAT_FILTER.format(
                timestamp=self._init_process_timestamp
            ),
            assert_msg=(
                "CarPowerManagementService cancellation log not found in"
                " logcat."
            ),
        )
        self._status = power_management.PWMStatus.ACTIVE
        self.log.info("Preparation canceled. Device is ACTIVE.")

    # --------------------------------------------------------------------------
    # Suspend / Resume RAM
    # --------------------------------------------------------------------------

    def prepare_to_suspend_to_ram(self) -> None:
        self.log.info("Preparing for RAM suspend on IVI.")

        # The preparation phase for IVI involves two sequential states in CPMS:
        # 1. SHUTDOWN_PREPARE: The device has acknowledged the suspend request.
        # 2. SUSPEND: The device has finished Garage Mode and dropped its wakelocks.
        # We explicitly wait for both to ensure we catch failures at the exact point they
        # occur. Note that the CPMS 'SUSPEND' state merely indicates readiness;
        # the device is not actually asleep until the hardware commit step later,
        # which is not part of this method.

        if self._status != power_management.PWMStatus.ACTIVE:
            raise power_management.PowerManagementError(
                "PWM is not in ACTIVE state. Current status:"
                f" {self._status.name}"
            )

        self._init_process_timestamp = self._adb.get_current_device_timestamp()

        # To ensure the verification of suspend resume is reliable, we update
        # the restart checkpoint to verify it does not change after resumed.
        # See b/484317350 for more information.
        self._dhi.checkpoint_no_silent_restart()

        self._adb.execute_shell_command(
            self.CAR_SERVICE_POWER_STATE.format(
                action=self.ACTION_RAM_SUSPEND_SIMULATE
            )
        )

        # TODO(b/543851328): Investigate replacing log polling with dumpsys
        # for more reliable power state verification.
        self.log.info("Verifying suspend preparation via logcat.")
        polling.wait_and_verify_expected_logs(
            self._adb,
            self.SHUTDOWN_PREPARE_LOG,
            logcat_args=self.CAR_POWER_LOGCAT_FILTER.format(
                timestamp=self._init_process_timestamp
            ),
            assert_msg=(
                "CarPowerManagementService shutdown prepare log not found in"
                " logcat."
            ),
        )

        # It is critical that we wait for CPMS to fully reach the SUSPEND ready state
        # (meaning it has completed Garage Mode, notified apps, and released its global
        # SleepLock). If we commit the suspend to the kernel prematurely while CPMS
        # is still in SHUTDOWN_PREPARE, the kernel will see active wakelocks and instantly
        # abort the suspend, causing consecutive test cases to fail.
        self.log.info(
            "Waiting for CPMS to finish Garage Mode and release wakelocks."
        )
        polling.wait_and_verify_expected_logs(
            self._adb,
            self.SUSPEND_READY_LOG,
            logcat_args=self.CAR_POWER_LOGCAT_FILTER.format(
                timestamp=self._init_process_timestamp
            ),
            timeout=30,
            assert_msg=(
                "CarPowerManagementService did not reach SUSPEND ready state."
            ),
        )

        self._status = power_management.PWMStatus.PREPARED_FOR_RAM_SUSPEND
        self.log.info("Prepared successfully for RAM Suspend.")

    def _commit_suspend_to_ram(self) -> None:
        self.log.info("Committing suspend to RAM using echo mem.")
        # Writing to /sys/power/state blocks the shell until the device resumes.
        # We execute it asynchronously in a subprocess. If executed synchronously
        # with a timeout, the framework will kill the adb process on timeout, which
        # causes the device to abort the sleep state and instantly wake back up.
        self._adb.execute_shell_command_in_subprocess(
            self.COMMIT_SUSPEND_SUBPROCESS_NAME, self.COMMIT_SUSPEND_CMD
        )

    def _finalize_resume_from_ram(self) -> None:
        self.log.info("Restoring Android state and verifying resume.")

        # Clean up the suspend subprocess. Although the process typically dies naturally
        # when the ADB connection drops during sleep, this ensures it is reaped and
        # removed from the framework's internal tracking map to prevent leaks.
        self._adb.terminate_subprocess(self.COMMIT_SUSPEND_SUBPROCESS_NAME)

        self._adb.execute_shell_command(
            self.CAR_SERVICE_POWER_STATE.format(action=self.ACTION_RAM_RESUME)
        )

        polling.wait_and_verify_expected_logs(
            self._adb,
            self.RESUME_SUCCESS_LOG,
            logcat_args=self.CAR_POWER_LOGCAT_FILTER.format(
                timestamp=self._init_process_timestamp
            ),
            assert_msg=(
                "CarPowerManagementService resume success log not found in"
                " logcat."
            ),
        )

        self.log.info("Waiting for CPMS to fully restore power policy.")
        polling.wait_and_verify_expected_logs(
            self._adb,
            self.RESUME_READY_LOG,
            # We omit the '-s CarPowerManagementService' filter here because the
            # power policy log is emitted by carpowerpolicyd.
            logcat_args=f"-t '{self._init_process_timestamp}'",
            assert_msg=(
                "Timeout waiting for carpowerpolicyd to restore the system"
                " power policy."
            ),
        )

    # --------------------------------------------------------------------------
    # Suspend / Resume Disk
    # --------------------------------------------------------------------------

    def prepare_to_suspend_to_disk(self) -> None:
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error("prepare_to_suspend_to_disk")

    def _commit_suspend_to_disk(self) -> None:
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error("_commit_suspend_to_disk")

    def _finalize_resume_from_disk(self) -> None:
        # TODO(b/525021559): Support suspend and resume from disk on IVI.
        self._not_implemented_error("_finalize_resume_from_disk")

    # --------------------------------------------------------------------------
    # Power Off / On
    # --------------------------------------------------------------------------

    def prepare_to_power_off(self) -> None:
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error("prepare_to_power_off")

    def _commit_power_off(self) -> None:
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error("_commit_power_off")

    def _finalize_power_on(self) -> None:
        # TODO(b/525021182): Support power-off and power-on on IVI.
        self._not_implemented_error("_finalize_power_on")
