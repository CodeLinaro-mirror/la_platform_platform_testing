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

import os
import pkgutil
import sys
import unittest


def load_all_tests() -> unittest.TestSuite:
    """Dynamically discovers and loads all test modules in this folder."""
    tests_dir = os.path.dirname(os.path.abspath(__file__))

    test_modules = [
        f"{__package__}.{module_name}"
        for _, module_name, _ in pkgutil.iter_modules([tests_dir])
        if module_name.startswith("test_") or module_name.endswith("_test")
    ]

    return unittest.defaultTestLoader.loadTestsFromNames(test_modules)


if __name__ == "__main__":
    runner = unittest.TextTestRunner(verbosity=2)
    result = runner.run(load_all_tests())
    sys.exit(not result.wasSuccessful())
