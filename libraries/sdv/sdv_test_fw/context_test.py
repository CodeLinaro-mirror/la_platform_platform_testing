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

import unittest

from sdv_test_fw import context


class ContextTest(unittest.TestCase):

    def test_is_local_run_true(self):
        user_params = {'env': 'local'}
        self.assertTrue(context.is_local_run(user_params))

    def test_is_local_run_false_other_env(self):
        user_params = {'env': 'remote'}
        self.assertFalse(context.is_local_run(user_params))

    def test_is_local_run_false_missing_env_key(self):
        user_params = {'other_key': 'value'}
        self.assertFalse(context.is_local_run(user_params))

    def test_is_local_run_false_empty_params(self):
        self.assertFalse(context.is_local_run({}))

    def test_is_multivm_request_true(self):
        user_params = {'number_of_devices': 2}
        self.assertTrue(context.is_multivm_request(user_params))

    def test_is_multivm_request_false_single_device(self):
        user_params = {'number_of_devices': 1}
        self.assertFalse(context.is_multivm_request(user_params))

    def test_is_multivm_request_false_missing_key(self):
        user_params = {'other_key': 'value'}
        self.assertFalse(context.is_multivm_request(user_params))

    def test_is_multivm_request_false_empty_params(self):
        self.assertFalse(context.is_multivm_request({}))


if __name__ == '__main__':
    unittest.main()
