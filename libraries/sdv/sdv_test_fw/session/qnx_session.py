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

"""Module for QNX-specific SSH session management and process control."""

import logging

from sdv_test_fw.session import ssh_session


class QnxSessionError(ssh_session.SshSessionError):
    """Base exception for QNX session errors."""


class QnxSession(ssh_session.SshSession):
    """Manages an SSH session to the QNX hypervisor.

    This class extends SshSession to provide specialized process management
    utilities specific to the QNX operating system, such as pidin-based
    process lookups.
    """

    LOCAL_PORT = 12222
    LAB_PORT = 22
    SSH_USERNAME = "root"
    SSH_PASSWORD = "root"

    # Native QNX filtering: -p <process_name> filters by name
    # -f aA provides all arguments and the full process name
    _CMD_PIDIN_BY_NAME = "pidin -p {process_name} -f aA"

    # We use grep with a bracketed pattern to avoid matching the grep process itself
    _CMD_PIDIN_BY_PATTERN = "pidin -f aA | grep {bracketed_pattern}"

    def __init__(self, ip: str, is_local_run: bool = False):
        """Initializes the QnxSession.

        Args:
            ip: The IP of the hypervisor.
            is_local_run: Whether the test is running locally or in a lab.
        """
        logging.info("QNX IP: %s", ip)

        port = self.LOCAL_PORT if is_local_run else self.LAB_PORT
        logging.info("QNX port: %s", port)

        super().__init__(
            ip=ip,
            port=port,
            username=self.SSH_USERNAME,
            password=self.SSH_PASSWORD,
        )

        # Add QNX to logs information.
        self.log.extra["extra_label"] = "QNX"

    def _filter_process_info_rows(
        self, pidin_output_lines: list[str]
    ) -> list[str]:
        """Filters raw pidin output to extract valid process data rows.

        Example pidin_output_lines:
           pid Arguments
         200732 dummy_proc /path/to/dummy1.conf
         200732 dummy_proc /path/to/dummy2.conf

        Args:
            pidin_output_lines: Raw lines returned from a pidin command.

        Returns:
            A list of stripped strings containing only data rows (starting with
            PIDs).
        """
        # 1. strip() removes whitespace
        # 2. split()[0].isdigit() ensures the line starts with a PID (ignoring headers)
        processes_info = [
            line.strip()
            for line in pidin_output_lines
            if line.strip() and line.split()[0].isdigit()
        ]

        logging.debug("Processes info %s", processes_info)
        return processes_info

    def send_command(
        self,
        command: str,
        timeout: int = 5,
        output_last_line_only: bool = False,
    ) -> list[str] | str:
        """Sends a command to the host and returns the output.

        Overrides the base SshSession method to catch any underlying
        SshSessionError and re-raise it as QnxSessionError.

        Args:
            command: The command string to execute.
            timeout: The timeout in seconds to wait for the command to finish.
            output_last_line_only: If True, returns only the last line of the
              output.

        Returns:
            A list of output lines, or a single string containing the last line
            if output_last_line_only is True.

        Raises:
            QnxSessionError: If there is any error running the command in QNX.
        """
        try:
            return super().send_command(command, timeout, output_last_line_only)
        except ssh_session.SshSessionError as e:
            raise QnxSessionError(f"Command failed in QNX: {e}") from e

    def get_processes_info_by_name(self, process_name: str) -> list[str]:
        """Retrieves process information filtering by the executable name.

        Args:
            process_name: The name of the process/executable to search for.

        Returns:
            A list of strings representing the process info lines.
        """
        if not process_name:
            return []

        output_lines = self.send_command(
            self._CMD_PIDIN_BY_NAME.format(process_name=process_name)
        )

        return self._filter_process_info_rows(output_lines)

    def get_processes_info_by_pattern(self, pattern: str) -> list[str]:
        """Retrieves process info by searching for a pattern in the arguments.

        Args:
            pattern: String pattern to search for within process arguments.

        Returns:
            A list of strings representing the process info lines.
        """
        if not pattern:
            return []

        # Split pattern to insert brackets so grep process is ignored:
        # e.g., 'pattern' -> '[p]attern'
        bracketed_pattern = f"[{pattern[0]}]{pattern[1:]}"
        output_lines = self.send_command(
            self._CMD_PIDIN_BY_PATTERN.format(
                bracketed_pattern=bracketed_pattern
            )
        )

        return self._filter_process_info_rows(output_lines)

    def get_pids(
        self, process_name: str | None = None, pattern: str | None = None
    ) -> list[str]:
        """Gets a list of PIDs matching either a process name or a pattern.

        The arguments are mutually exclusive, only one of them is expected.

        Args:
            process_name: The name of the process/executable to match.
            pattern: A substring pattern to match in the arguments.

        Returns:
            A list of PIDs as strings.

        Raises:
            QnxSessionError: If both or neither arguments are provided.
        """
        if process_name and pattern:
            raise QnxSessionError(
                "Only process_name or pattern should be provided."
            )

        if pattern:
            processes_info = self.get_processes_info_by_pattern(pattern)
        elif process_name:
            processes_info = self.get_processes_info_by_name(process_name)
        else:
            raise QnxSessionError(
                "Expected process_name or pattern not provided."
            )

        # The pid is expected to be the first element
        pids = [info.split()[0] for info in processes_info]

        logging.debug("List of processes pids: %s", pids)
        return pids

    def get_pid_filtered_by_pattern(
        self, process_name: str, pattern: str
    ) -> str | None:
        """Gets the PID of a process by name, further filtered by a pattern.

        Args:
            process_name: The name of the process/executable to search for.
            pattern: A substring pattern to match in the arguments.

        Returns:
            The PID as a string, or None if no match is found.
        """
        processes_info = self.get_processes_info_by_name(process_name)
        for process_info in processes_info:
            if pattern in process_info:
                # Expects PID as first column from process 'pidin'
                pid = process_info.split()[0]
                logging.debug(
                    "Process %s with pattern %s found: %s",
                    process_name,
                    pattern,
                    pid,
                )
                return pid

        logging.debug(
            "Process %s with pattern %s not found", process_name, pattern
        )
        return None

    def process_is_running(
        self, process_name: str | None = None, pattern: str | None = None
    ) -> bool:
        """Checks if any processes matching the criteria are currently running.

        The arguments are mutually exclusive, only one of them is expected.

        Args:
            process_name: The name of the process/executable to check.
            pattern: A substring pattern to check in the arguments.

        Returns:
            True if matching processes are found, False otherwise.

        Raises:
            QnxSessionError: If both or neither arguments are provided.
        """
        pids = self.get_pids(process_name=process_name, pattern=pattern)
        return bool(pids)
