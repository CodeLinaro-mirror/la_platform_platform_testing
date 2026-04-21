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

from sdv_test_fw.session import ssh_session


class QnxSession(ssh_session.SshSession):
    """Manages an SSH session to the QNX hypervisor."""

    LOCAL_PORT = 12222
    LAB_PORT = 22
    SSH_USERNAME = "root"
    SSH_PASSWORD = "root"

    def __init__(self, ip: str, is_local_run: bool = False):
        logging.info(f"QNX IP: {ip}")

        port = self.LOCAL_PORT if is_local_run else self.LAB_PORT
        logging.info(f"QNX port: {port}")

        super().__init__(
            ip=ip,
            port=port,
            username=self.SSH_USERNAME,
            password=self.SSH_PASSWORD,
        )

        # Add QNX to logs information.
        self.log.extra["extra_label"] = "QNX"
