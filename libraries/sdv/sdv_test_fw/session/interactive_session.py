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

"""Create detachable sessions to interact using pexpect"""

import logging
from mobly import asserts
import pexpect


class SessionLoggerAdapter(logging.LoggerAdapter):
    """Adds [Session|adb_serial|extra_label] prefix to all log messages."""

    def process(self, msg, kwargs):
        adb_serial = self.extra.get("adb_serial")
        session_label = self.extra.get("extra_label")

        # Format: [Session|adb_serial|extra_label]
        label = "|".join(
            [s for s in ["Session", adb_serial, session_label] if s]
        )

        return f"[{label}] {msg}", kwargs


class Session:
    """Represents an interactive session."""

    def __init__(self, adb_serial=None, session_label=None):
        """Initializes and starts the session.

        Args:
            adb_serial (str, optional): The serial number of the device to
              connect to. If not provided, the session will be started in a
              shell.
            session_label (str, optional): Identifier of the session to be used
              for logs with format [Session|adb_serial|session_label] <log>
        """
        self.adb_serial = adb_serial

        self.log = SessionLoggerAdapter(
            logging.getLogger(__name__),
            {"adb_serial": adb_serial, "extra_label": session_label},
        )

        self.session = self._create_session()

    def __del__(self):
        """Destructor to ensure session is closed."""
        self.close(force=True)

    def _create_session(self):
        """Creates the interactive session.

         Returns:
            pexpect.spawn: The pexpect session object.

        Raises:
            Exception: If there is an error creating the session.
        """
        self.log.info("Connect to session.")
        try:
            if self.adb_serial:
                return pexpect.spawn(f"adb -s {self.adb_serial} shell")
            else:
                return pexpect.spawn("/bin/bash")
        except pexpect.ExceptionPexpect as e:
            raise Exception(f"Error creating session: {e}")

    def reconnect(self):
        """Restarts the interactive session

        Pexpect sessions are tied to the lifecycle of a specific child process.
        To reconnect, the current process must be terminated and a new one
        spawned. This method closes the existing session and replaces it with
        a new instance.
        """
        self.log.info("Reconnect to session.")
        self.session.close(force=True)
        self.session = self._create_session()

    def send_command(self, command):
        """Sends a command to the session.

        Args:
            command (str): The command to be sent to the session.

        Returns:
            None: This method does not return any value. It sends the command
            and handles the interaction with the session.
        """
        self.log.info("Send command: %s", command)
        self.session.sendline(command)

    def get_output(self):
        """Retrieve the output of the session.

        Returns:
            str: This method decodes the output from the session's buffer
            and returns it as a string.
        """
        return self.session.before.decode("utf-8")

    def close(self, force=False):
        """Closes the session

        Args:
            force (bool, optional): Force to close the session. False by
              default.
        """
        self.log.info("Close session.")
        self.session.close(force=force)

    def send_command_and_wait_for_outputs(self, command, outputs, timeout=30):
        """Sends a command and waits for expected output.

        Args:
            command (str): The command to send.
            outputs (list): A list of strings to wait for in the output.
            timeout (int): The timeout in seconds to wait for the output.
        """
        self.send_command(command)
        self.expect_outputs(outputs, timeout)

    def expect_outputs(self, outputs, timeout=30):
        """Waits for all expected outputs in the session.

        This method searches for a list of patterns in the session's output.
        If any pattern is not found within the specified timeout, the test
        fails.

        Args:
            outputs (list of str): A list of patterns to search for in the
              session output. Each pattern can be a regular expression or a
              simple string.
            timeout (int, optional): The timeout in seconds for each pattern
              search. Defaults to 30.

        Raises:
            AssertionError: If any pattern is not found in the output within the
              specified timeout.
        """
        asserts.assert_true(
            self.match_outputs(outputs, timeout),
            msg=f"Expected outputs {outputs} were not found within {timeout}s",
        )

    def match_outputs(self, outputs, timeout=30) -> bool:
        """Waits for all expected outputs in the session.

        This method searches for a list of patterns in the session's output.
        If any pattern is not found (due to timeout or EOF), it logs a warning
        and returns False instead of failing the test or raising an exception.

        Important: In tests, use `expect_outputs` instead of this method unless
        there is a specific scenario where the test does not require to fail if
        the output is not found.

        Args:
            outputs (list of str): A list of patterns to search for in the
              session output. Each pattern can be a regular expression or a
              simple string.
            timeout (int, optional): The timeout in seconds for each pattern
              search. Defaults to 30.

        Returns:
            bool: True if all patterns were matched, False if a timeout or EOF
            occurred.
        """
        for text in outputs:
            self.log.info("Waiting for output: %s", text)
            try:
                self.session.expect(text, timeout=timeout)
            except (pexpect.TIMEOUT, pexpect.EOF) as e:
                self.log.warning(
                    "Output '%s' was not found within %s seconds due to %s.",
                    text,
                    timeout,
                    type(e).__name__,
                )
                self.log.debug(
                    "Session content at failure:\n%s", self.get_output()
                )
                return False
        return True
