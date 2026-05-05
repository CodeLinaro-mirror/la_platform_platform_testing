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

import dataclasses
import enum
import logging
from typing import List

from mobly import signals
from sdv_test_fw.device import sdv_info
from sdv_test_fw.session import qnx_session
from sdv_test_fw.session import ssh_session


class QvmStatus(str, enum.Enum):
    """Supported VM states on the QNX host."""

    RUNNING = "running"
    SUSPENDED = "suspended"
    NOT_AVAILABLE = "not available"
    UNKNOWN = "unknown"

    @classmethod
    def from_str(cls, status: str) -> "QvmStatus":
        """Parses a status string into a QvmStatus member.

        Args:
            status: The string representation of the status.

        Returns:
            The corresponding QvmStatus enum member. Returns UNKNOWN if the
            input string is not recognized.
        """
        try:
            return cls(status)
        except ValueError:
            logging.warning("Unknown QVM status: %s", status)
            return cls.UNKNOWN


class QvmManagerError(signals.ControllerError):
    """Base exception for all QvmManager errors."""


@dataclasses.dataclass
class Qvm:
    """Information and state of a QNX Virtual Machine (QVM) instance."""

    name: str
    dev_file: str
    config_path_template: str = "/guests/android/{name}/{name}.conf"

    # Internal state, updated by the QvmManager.
    _pid: str | None = dataclasses.field(init=False, default=None, repr=False)

    @property
    def pid(self) -> str | None:
        """The cached process ID of the VM, or None if not provided yet."""
        return self._pid

    @property
    def config_path(self) -> str:
        """The absolute path to the VM's configuration file on the QNX host."""
        return self.config_path_template.format(name=self.name)

    @property
    def daemon_label(self) -> str:
        """Unique label for identifying the fake power button daemon for this VM."""
        return f"powerbtn-daemon-{self.name}"

    def store_current_pid(self, pid: str):
        """Stores the process ID in the internal state.

        Args:
            pid: The process ID string to store.
        """
        self._pid = pid


class QvmManager:
    """Manages QNX Virtual Machine (QVM) hypervisor operations.

    This manager provides an interface to interact with VMs running on a QNX
    host, including status monitoring and power button simulation.
    """

    _QVM_PROCESS_NAME = "qvm"

    _CMD_START_FAKE_POWERBTN_DAEMON = (
        "on -d -t /dev/null sh -c '(while true; do sleep 98765; done) >"
        " {dev_file}' {daemon_label}"
    )
    _CMD_ADDRESS = (
        'awk \'/vdev pl011/ {{s=1}} /^$/ {{s=0}} s==1 && $1 == "loc" {{print'
        " $2}}' '{config_path}'"
    )
    # Command to enable wakeup on the device side.
    _CMD_DEVICE_ENABLE_WAKEUP = (
        "echo enabled >"
        " /sys/devices/platform/vdevs/{address}.uart/tty/ttyAMA0/power/wakeup"
    )

    _CMD_FAKE_POWERBTN = "echo >> {dev_file}"

    _CMD_VM_STATUS = (
        "[ -e /dev/qvm/{qvm_name}/env ] && {{ "
        "cat /dev/qvm/{qvm_name}/env "
        "| grep 'last_known_ip' "
        "| awk 'NR > 1 {{ if ($5 != \"0\") exit 1 }}' "
        f"&& echo '{QvmStatus.SUSPENDED.value}' "
        f"|| echo '{QvmStatus.RUNNING.value}'; "
        "}} "
        f"|| echo '{QvmStatus.NOT_AVAILABLE.value}'"
    )

    def __init__(self, hypervisor_ip: str, is_local_run: bool):
        """Initializes QvmManager.

        Args:
          hypervisor_ip: IP to QNX hypervisor.
          is_local_run: A boolean indicating if the test is running locally,
            which affects the SSH port used.
        """
        self._qnx_host = qnx_session.QnxSession(hypervisor_ip, is_local_run)

        # Register supported QVMs. Each VM must be prepared via prepare_vm()
        # before interaction.
        self._vms: dict[str, Qvm] = {
            sdv_info.QVM_CORE_1: Qvm(
                name=sdv_info.QVM_CORE_1, dev_file="/dev/ttyp6"
            ),
            sdv_info.QVM_CORE_2: Qvm(
                name=sdv_info.QVM_CORE_2, dev_file="/dev/ttyp7"
            ),
        }

    def _get_vm(self, guest_name: str) -> Qvm:
        """Retrieves a registered Qvm instance by name.

        Args:
            guest_name: The name of the guest VM to retrieve.

        Returns:
            The corresponding Qvm object.

        Raises:
            QvmManagerError: If no VM with the given name is registered.
        """
        if guest_name not in self._vms:
            raise QvmManagerError(f"VM {guest_name} is not registered.")
        return self._vms[guest_name]

    def _send_to_qnx(
        self,
        command: str,
        timeout: int = 5,
        output_last_line_only: bool = False,
        error_msg: str | None = None,
    ) -> list[str] | str:
        """Sends a command to the QNX host and handles potential errors.

        This is a wrapper around QnxSession.send_command that catches
        QnxSessionError and re-raises it as QvmManagerError for better
        context.

        Args:
            command: The command string to execute.
            timeout: The timeout in seconds.
            output_last_line_only: If True, return only the last line of output.
            error_msg: A custom error message for the exception if the command
              fails.

        Returns:
            The command output, as a list of lines or a single string.

        Raises:
            QvmManagerError: If the command execution fails.
        """
        try:
            return self._qnx_host.send_command(
                command, timeout, output_last_line_only
            )
        except qnx_session.QnxSessionError as e:
            msg = (
                error_msg
                if error_msg
                else f"Failed to send command to QNX: {command}"
            )
            raise QvmManagerError(msg) from e

    def _is_fake_powerbtn_daemon_running(self, qvm: Qvm) -> bool:
        """Checks if the fake power button daemon is already running.

        Args:
            qvm: The Qvm object.

        Returns:
            True if running, False otherwise.
        """
        return self._qnx_host.process_is_running(pattern=qvm.daemon_label)

    def _start_fake_powerbtn_daemon(self, qvm: Qvm):
        """Starts a background daemon on QNX to simulate power button events.

        The daemon is a long-running 'sleep' process whose output is redirected
        to the VM's serial device file. Writing to this file (see powerbtn())
        simulates a power button press.

        Important: These daemon processes cannot be killed after the test
        finished (b/487626556) so we try to minimize the impact on the
        hypervisor by ensuring the daemon is only started once per VM.

        Args:
            qvm: The Qvm object for which to start the daemon.
        """
        logging.info("Start daemon %s in hypervisor", qvm.daemon_label)

        if self._is_fake_powerbtn_daemon_running(qvm):
            logging.info("Daemon %s already running", qvm.daemon_label)
            return

        self._send_to_qnx(
            command=self._CMD_START_FAKE_POWERBTN_DAEMON.format(
                dev_file=qvm.dev_file,
                daemon_label=qvm.daemon_label,
            )
        )

    # ==========================================================================
    # Public Interface
    # ==========================================================================

    def connect(self):
        """Establishes the SSH connection to QNX.

        Raises:
            QvmManagerError: If the connection fails.
        """
        # TODO(509815411): Use QnxSession once consolidated.
        try:
            self._qnx_host.connect()
        except ssh_session.SshSessionError as e:
            raise QvmManagerError("Failed to connect to QNX host.") from e

    def disconnect(self):
        """Terminates the SSH session to QNX."""
        self._qnx_host.disconnect()

    def prepare_vm(self, guest_name: str):
        """Prepares a VM for interaction.

        Preparation includes:
        1) Discovering and caching the PID of the running VM process.
        2) Ensuring the fake power button daemon is running.

        Args:
            guest_name: The name of the guest VM to prepare (e.g., 'sdv-1').

        Raises:
            QvmManagerError: If the VM is not registered or not running.
        """
        logging.info("One-time preparation for VM %s", guest_name)
        qvm = self._get_vm(guest_name)
        self.update_vm_pid(guest_name)
        self._start_fake_powerbtn_daemon(qvm)

    def update_vm_pid(self, guest_name: str) -> str:
        """Finds and stores the PID of a running VM process.

        Args:
            guest_name: The name of the guest VM to update.

        Returns:
            pid: Current PID of the QVM process.

        Raises:
            QvmManagerError: If the VM process cannot be found on the host.
        """
        qvm = self._get_vm(guest_name)
        pid = self._qnx_host.get_pid_filtered_by_pattern(
            process_name=self._QVM_PROCESS_NAME, pattern=qvm.name
        )
        if pid is None:
            raise QvmManagerError(f"VM {qvm.name} is not running.")
        qvm.store_current_pid(pid)

        return pid

    def powerbtn(self, guest_name: str):
        """Simulates a power button press for the given VM.

        This writes to the VM's serial device file, which is monitored by the
        fake power button daemon.

        Note: This functionality requires setup in the device side as well. It
        should be enabled using the UART VDEV address (which can be retrieved
        using get_uart_vdev_address method).

        Args:
            guest_name: The name of the guest VM to send the event to.

        Raises:
            QvmManagerError: If the simulation command fails.
        """
        qvm = self._get_vm(guest_name)

        self._send_to_qnx(
            command=self._CMD_FAKE_POWERBTN.format(dev_file=qvm.dev_file),
            error_msg=f"Failed to press power button for {qvm.name}",
        )

    def get_vm_status(self, guest_name: str) -> QvmStatus:
        """Retrieves the current running status of a VM.

        Queries the QNX host to determine if the VM is Running, Suspended,
        or Not Available.

        Args:
            guest_name: The name of the guest VM to check.

        Returns:
            The current state as a QvmStatus enum member.

        Raises:
            QvmManagerError: If the status query command fails.
        """
        qvm = self._get_vm(guest_name)

        status_output = self._send_to_qnx(
            command=self._CMD_VM_STATUS.format(qvm_name=qvm.name),
            output_last_line_only=True,
        )
        status = QvmStatus.from_str(status_output)
        logging.debug("VM %s status: %s", qvm.name, status)

        # If the VM is not available, we log an error with the live PID to
        # assist in debugging.
        if status == QvmStatus.NOT_AVAILABLE:
            pid = self.get_current_vm_pid(guest_name)
            logging.error(
                "VM %s status is NOT_AVAILABLE. Live PID: %s",
                qvm.name,
                pid,
            )

        return status

    def get_current_vm_pid(self, guest_name: str) -> str | None:
        """Retrieves the current PID of a VM directly from the QNX host.

        Args:
            guest_name: The name of the guest VM.

        Returns:
            The PID string if found, otherwise None.
        """
        qvm = self._get_vm(guest_name)
        pid = self._qnx_host.get_pid_filtered_by_pattern(
            process_name=self._QVM_PROCESS_NAME, pattern=qvm.name
        )
        return pid

    def get_stored_vm_pid(self, guest_name: str) -> str | None:
        """Gets the cached PID for a VM.

        Returns the PID captured during the last call to prepare_vm() or
        update_vm_pid().

        Args:
            guest_name: The name of the guest VM.

        Returns:
            The cached PID string, or None if it hasn't been set.
        """
        qvm = self._get_vm(guest_name)
        return qvm.pid

    def get_device_enable_powerbtn_cmd(self, guest_name: str) -> str:
        """Builds the command to enable fake powerbtn in the device.

        This method queries the QVM configuration on the host to find the
        UART VDEV address and build the corresponding command to run in the
        device.

        Args:
            guest_name: The name of the guest VM.

        Returns:
            The Android device cmd to enable fake powerbtn.

        Raises:
            QvmManagerError: If the address retrieval fails.
        """
        qvm = self._get_vm(guest_name)

        # The command output is in hex format (e.g., 0x1c090000). We only
        # need the value following the '0x' prefix.
        uart_vdev_address = self._send_to_qnx(
            command=self._CMD_ADDRESS.format(config_path=qvm.config_path),
            output_last_line_only=True,
        ).removeprefix("0x")

        logging.info(
            "VM %s raw UART VDEV address: %s", qvm.name, uart_vdev_address
        )

        device_enable_powerbtn_cmd = self._CMD_DEVICE_ENABLE_WAKEUP.format(
            address=uart_vdev_address
        )

        logging.info(
            "Device enable wakeup command for %s: %s",
            guest_name,
            device_enable_powerbtn_cmd,
        )

        return device_enable_powerbtn_cmd
