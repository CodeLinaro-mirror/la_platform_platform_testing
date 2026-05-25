#  Copyright (C) 2026 The Android Open Source Project
#
#  Licensed under the Apache License, Version 2.0 (the "License");
#  you may not use this file except in compliance with the License.
#  You may obtain a copy of the License at
#
#       http://www.apache.org/licenses/LICENSE-2.0
#
#  Unless required by applicable law or agreed to in writing, software
#  distributed under the License is distributed on an "AS IS" BASIS,
#  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
#  See the License for the specific language governing permissions and
#  limitations under the License.

"""Common utilities for flag annotation decorators."""

from typing import List
import unittest
from android.platform.test.flag import flag_value_provider


def check_flags_and_skip(
    test_instance,
    flags: List[str],
    device_name: str,
    func_name: str,
    should_skip: bool,
):
  """Checks the flag values and skips the test if requirements are not met."""
  device = getattr(test_instance, device_name, None)
  provider = flag_value_provider.FlagValueProvider(device)
  for flag in flags:
    is_enabled = provider.get_boolean(flag)
    # If should_skip is True, we skip when the flag is enabled.
    # If should_skip is False, we skip when the flag is disabled.
    if is_enabled == should_skip:
      status = "enabled" if should_skip else "disabled"
      reason = f"Flag {flag} is {status}. Skipping test {func_name}"
      try:
        from mobly import base_test
        from mobly import signals

        if isinstance(test_instance, base_test.BaseTestClass):
          raise signals.TestSkip(reason)
      except ImportError:
        pass
      raise unittest.SkipTest(reason)
