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

from cuj22_common.sdv_cuj22_base import SdvCuj22Base

SETPROP_PERSIST_ORCH_FOO_SERVER = (
    'setprop persist.sdv.orchestrator_config_path'
    ' "etc/orch/vm_foo_orch_config.textproto"'
)
SETPROP_PERSIST_ORCH_BAR_CLIENT = (
    'setprop persist.sdv.orchestrator_config_path'
    ' "etc/orch/vm_bar_orch_config.textproto"'
)


class SdvCuj22BaseHW(SdvCuj22Base):

    def setup_cuj22_devices_hw(self):
        self.sdv_device_server = self.get_device('device1')
        self.sdv_device_client = self.get_device('device2')

        # TODO(b/467541199): Remove adb_device_* from SdvCuj22Base and use
        # sdv_device_* instead to support extended functionality. We still need
        # adb_device_* for supporting the base class functionality.
        self.adb_device_server = self.sdv_device_server.adb()
        self.adb_device_client = self.sdv_device_client.adb()

        self.sdv_device_server.adb().execute_shell_command(
            SETPROP_PERSIST_ORCH_FOO_SERVER
        )
        self.sdv_device_server.adb().reboot_device_and_verify_logcat()

        self.sdv_device_client.adb().execute_shell_command(
            SETPROP_PERSIST_ORCH_BAR_CLIENT
        )
        self.sdv_device_client.adb().reboot_device_and_verify_logcat()

    def verify_logcat_content_suspend_resume_tests(
        self, n_occurrences=3, timeout=60
    ):
        self.verify_logs_pub_sub_foo_message()
        self.verify_increasing_occurrences_of_pub_sub_foo_message(
            n_occurrences=n_occurrences, timeout=timeout
        )
        self.verify_logs_rpc_foo_in_client()
        self.verify_increasing_occurrences_of_rpc_foo_in_client(
            n_occurrences=n_occurrences, timeout=timeout
        )
