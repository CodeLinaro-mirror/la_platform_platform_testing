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

"""RequiresFlagsDisabled decorator."""

import functools
from typing import List
from android.platform.test.flag import flag_annotation_util


class RequiresFlagsDisabled(object):
  """Skips the test if any of the specified feature flags are enabled.

  Args:
      flags: the list of feature flags that require to be disabled.

  Example:
      @RequiresFlagsDisabled(flags=['com.android.example.flag1'])
  """

  def __init__(self, flags: List[str], device_name: str = "dut"):
    self._flags = flags
    self._device_name = device_name

  def __call__(self, func):
    @functools.wraps(func)
    def wrapper(*args, **kwargs):
      flag_annotation_util.check_flags_and_skip(
          args[0],
          self._flags,
          self._device_name,
          func.__name__,
          should_skip=True,
      )
      return func(*args, **kwargs)

    return wrapper
