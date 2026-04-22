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

"""Performance test for APEX Size collection."""

import logging

from sdv_perf_dashboard import crystalball_exporter
from sdv_test_fw.test_execution import sdv_base_test
from sdv_test_fw.test_execution import sdv_test_runner


class SdvPerformanceApexSizeTest(sdv_base_test.SdvBaseTestClass):
    """Measures APEX size footprint."""

    def setup_class(self):
        super().setup_class()
        self.apex_size_metrics = {}
        self.device = self.get_device('device1').adb()

    def test_apex_size(self):
        target_paths = [
            '/product/apex/com.android.sdv.sample.apex.provider.apex',
            '/product/apex/com.android.sdv.sample.perf5.apex'
        ]

        for path in target_paths:
            logging.info(f'Retrieving size for APEX: {path}')
            # using stat -c %s to get file size in bytes
            cmd = f'stat -c %s {path}'
            output = self.device.execute_shell_command(cmd)

            if output:
                output = output.strip()
                try:
                    size_bytes = int(output)
                    size_kb = size_bytes // 1024

                    safe_proc_name = (
                        path.split('/')[-1]
                        .replace('.', '_')
                        .replace('-', '_')
                    )

                    metric_key = f'{safe_proc_name}_size_kb'
                    self.apex_size_metrics[metric_key] = size_kb
                    logging.info(f'Recorded {metric_key}: {size_kb} KB')
                except ValueError:
                    logging.error(f'Failed to parse apex size from output: {output}')
            else:
                logging.error(f'Failed to execute command{cmd} or empty output for {path}')

        if self.apex_size_metrics:
            crystalball_exporter.export_to_crystalball(
                data=self.apex_size_metrics,
                output_dir=self.device.log_path(),
                test_name='apex_size',
                omit_base_name=False,
            )

if __name__ == '__main__':
    sdv_test_runner.run()
