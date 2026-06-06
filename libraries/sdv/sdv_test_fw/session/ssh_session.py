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

from mobly import signals
import pexpect
from pexpect import pxssh


class SessionLoggerAdapter(logging.LoggerAdapter):
    """Adds [SSH|ip:port|extra_label] prefix to all log messages."""

    def process(self, msg, kwargs):
        ip = self.extra.get("ip")
        port = self.extra.get("port")
        extra_label = self.extra.get("extra_label")

        # Format: [SSH|192.168.1.1:22|OptionalLabel]
        label = "|".join([s for s in ["SSH", f"{ip}:{port}", extra_label] if s])

        return f"[{label}] {msg}", kwargs


class SshSessionError(signals.ControllerError):
    """Base exception for all SSH session errors."""

    pass


class SshSession:
    """Manages an SSH session to a remote host for executing commands."""

    error_class = SshSessionError

    def __init__(self, ip: str, port: int, username: str, password: str):
        """Initializes the SSH session manager.

        Args:
            ip: The IP address of the remote host.
            port: The SSH port to connect to.
            username: The SSH username.
            password: The SSH password.
        """
        self._ip = ip
        self._port = port
        self._username = username
        self._password = password
        self._session = None

        self.log = SessionLoggerAdapter(
            logging.getLogger(__name__), {"ip": ip, "port": port}
        )

    def __enter__(self):
        """Allows the use of SshSession in a 'with' statement.

        Returns:
            The current SshSession instance.
        """
        self.connect()
        return self

    def __exit__(self, exc_type, exc_val, exc_tb):
        """Ensures the connection is closed when exiting a 'with' block.

        Args:
            exc_type: The exception type, if an exception was raised.
            exc_val: The exception value, if an exception was raised.
            exc_tb: The traceback, if an exception was raised.
        """
        self.disconnect()

    def __del__(self):
        """Destructor to ensure the SSH session is safely closed."""
        self.disconnect()

    def connect(self):
        """Establishes the SSH connection to the host.

        Raises:
            SshSessionError: If the pxssh login fails.
        """
        self.log.info("Establish SSH connection.")
        try:
            self._session = pxssh.pxssh()
            self._session.login(
                self._ip,
                port=self._port,
                username=self._username,
                password=self._password,
            )
        except pxssh.ExceptionPxssh as e:
            raise self.error_class(f"pxssh failed on login: {e}") from e

    def disconnect(self):
        """Terminates the SSH connection."""
        if self._session:
            self.log.info("Terminate SSH connection.")
            self._session.logout()
            self._session = None

    @property
    def is_connected(self) -> bool:
        """Checks if the SSH session is currently active.

        Returns:
            True if the connection is active, False otherwise.
        """
        return bool(self._session and self._session.isalive())

    def send_command(
        self,
        command: str,
        timeout: int = 5,
        output_last_line_only: bool = False,
    ) -> list[str] | str:
        """Sends a command to the host and returns the output.

        Args:
            command: The command string to execute.
            timeout: The timeout in seconds to wait for the command to finish.
            output_last_line_only: If True, returns only the last line of the
              output.

        Returns:
            A list of output lines, or a single string containing the last line
            if output_last_line_only is True.

        Raises:
            SshSessionError: If the session is not connected or the command
            times out.
        """
        if not self._session:
            raise self.error_class(
                "SSH session is not connected. Call connect() first."
            )

        self.log.info(f"Send command through SSH: '{command}'")
        try:
            self._session.sendline(command)
            self._session.prompt(timeout=timeout)
        except pexpect.TIMEOUT as e:
            raise self.error_class(
                f"Command '{command}' timed out after {timeout} seconds."
            ) from e

        command_output = self._session.before.decode("utf-8")

        self.log.debug(
            f"SSH command output:\n```\n{command_output.rstrip()}\n```"
        )

        output_lines = command_output.splitlines()

        if output_last_line_only:
            last_line = output_lines[-1] if output_lines else ""
            self.log.debug(f"Return only last line: {last_line}")
            return last_line

        return output_lines
