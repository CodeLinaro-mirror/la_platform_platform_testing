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

"""A feature flag description, as parsed from `aflags list`."""

from enum import Enum


class AFlagsFeatureFlag:
  """A feature flag description, as parsed from `aflags list`."""

  class State(Enum):
    """The state of a flag (i.e. whether it's enabled or not)."""

    DISABLED = 1
    ENABLED = 2
    NONE = 3

  class Setter(Enum):
    """Where this flag was last set from."""

    DEFAULT = 1
    LOCAL = 2
    UNKNOWN = 3

  class Mutability(Enum):
    """Whether this flag is mutable or not."""

    READ_ONLY = 1
    READ_WRITE = 2

  def __init__(self, flag_string: str):
    """Constructor.

    Args:
        flag_string: A single line from aflags list, e.g. "com.my.flag enabled -
          default read-write system". For details on the format, see
          https://cs.android.com/android/_/android/platform/packages/modules/ConfigInfrastructure/+/10e9d364d124ec9339934429f2430630a46dc70c:aflags/src/main.rs;l=139-158
    """
    parts = flag_string.split()
    if len(parts) < 6:
      raise ValueError(
          f"Expected at least 6 parts in flag string, got {len(parts)}"
      )

    self._flag_name = parts[0]
    self._current_state = self._parse_current_state(parts[1])
    self._pending_state = self._parse_pending_state(parts[2])
    self._setter = self._parse_setter(parts[3])
    self._mutability = self._parse_mutability(parts[4])
    self._container = parts[5]

  @property
  def flag_name(self) -> str:
    return self._flag_name

  @property
  def current_state(self) -> State:
    return self._current_state

  @property
  def pending_state(self) -> State:
    return self._pending_state

  @property
  def setter(self) -> Setter:
    return self._setter

  @property
  def mutability(self) -> Mutability:
    return self._mutability

  @property
  def container(self) -> str:
    return self._container

  @staticmethod
  def _parse_current_state(state: str) -> State:
    if state == "enabled":
      return AFlagsFeatureFlag.State.ENABLED
    elif state == "disabled":
      return AFlagsFeatureFlag.State.DISABLED
    else:
      raise ValueError(f"Unknown current state: {state}")

  @staticmethod
  def _parse_pending_state(pending_state: str) -> State:
    if pending_state == "->enabled":
      return AFlagsFeatureFlag.State.ENABLED
    elif pending_state == "->disabled":
      return AFlagsFeatureFlag.State.DISABLED
    elif pending_state == "-":
      return AFlagsFeatureFlag.State.NONE
    else:
      raise ValueError(f"Unknown pending state: {pending_state}")

  @staticmethod
  def _parse_mutability(mutability: str) -> Mutability:
    if mutability == "read-only":
      return AFlagsFeatureFlag.Mutability.READ_ONLY
    elif mutability == "read-write":
      return AFlagsFeatureFlag.Mutability.READ_WRITE
    else:
      raise ValueError(f"Unknown mutability: {mutability}")

  @staticmethod
  def _parse_setter(setter: str) -> Setter:
    if setter == "default":
      return AFlagsFeatureFlag.Setter.DEFAULT
    elif setter == "local":
      return AFlagsFeatureFlag.Setter.LOCAL
    else:
      return AFlagsFeatureFlag.Setter.UNKNOWN

  def __str__(self):
    pending_str = "-"
    if self.pending_state == self.State.ENABLED:
      pending_str = "->enabled"
    elif self.pending_state == self.State.DISABLED:
      pending_str = "->disabled"

    mutability_str = "unknown"
    if self.mutability == self.Mutability.READ_ONLY:
      mutability_str = "read-only"
    elif self.mutability == self.Mutability.READ_WRITE:
      mutability_str = "read-write"

    return (
        f"{self.flag_name}\t{self.current_state.name.lower()}\t{pending_str}\t"
        f"{self.setter.name.lower()}\t{mutability_str}\t{self.container}"
    )
