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

"""Custom Mock classes for SDV Session testing."""

from unittest import mock


def MockInteractiveSession():
    """A factory that returns a configured MagicMock mimicking an InteractiveSession object."""
    session = mock.MagicMock()
    # Configure sensible defaults for typical interactive session operations
    session.match_outputs.return_value = True
    session.send_command_and_wait_for_outputs.return_value = []

    return session
