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

"""Flag value provider utility for Python tests."""

import logging
import pathlib
import zipfile

from android.platform.test.flag import aflags_feature_flag
from google.protobuf import text_format
from protos import aconfig_pb2


class FlagValueProvider:
  """Provides flag values from test resources (read-only) or device (read-write).

  For read-only flags, values are read from static aconfig pb at build time.
  For read-write flags, values are read from the device using aflags.
  """

  _static_flags_cache = None

  def __init__(self, android_device=None):
    if FlagValueProvider._static_flags_cache is None:
      FlagValueProvider._static_flags_cache = {}
      self._load_aconfig_pb_from_test_resources()

    self._android_device = android_device

  def _load_aconfig_pb_from_test_resources(self):
    current_path = pathlib.Path(__file__).resolve()
    root_path = None
    for parent in current_path.parents:
      if parent.is_file() and zipfile.is_zipfile(str(parent)):
        root_path = parent
        break

    if root_path is None:
      return

    with zipfile.ZipFile(root_path) as zip_file:
      for file_info in zip_file.infolist():
        if file_info.filename.endswith(".pb") or file_info.filename.endswith(
            ".textproto"
        ):
          logging.info(f"Loading pb file {file_info.filename}")
          with zip_file.open(file_info.filename) as file_obj:
            self._parse_pb(file_obj.read(), file_info.filename)

  def _parse_pb(self, content: bytes, filename: str) -> bool:
    try:
      flags = aconfig_pb2.parsed_flags()
      if filename.endswith(".textproto"):
        text_format.Parse(content.decode("utf-8"), flags)
      else:
        flags.ParseFromString(content)
      if not flags.parsed_flag:
        return False
      for flag in flags.parsed_flag:
        full_name = f"{flag.package}.{flag.name}"
        FlagValueProvider._static_flags_cache[full_name] = flag
      return True
    except Exception as e:
      logging.info(f"Invalid {filename}, ignoring: {e}")
      return False

  def get_boolean(self, flag_name: str) -> bool:
    """Gets the boolean value of a flag.

    Args:
        flag_name: The full flag name ({package}.{name}).

    Returns:
        The boolean value of the flag.
    """
    if flag_name not in FlagValueProvider._static_flags_cache:
      logging.info(
          f"Flag {flag_name} not found in static flags, regarding it as false."
      )
      return False

    flag = FlagValueProvider._static_flags_cache[flag_name]
    static_val = flag.state == aconfig_pb2.flag_state.ENABLED
    if flag.permission == aconfig_pb2.flag_permission.READ_ONLY:
      logging.info(
          f"Read flag value from test resources: {flag_name} -"
          f" {aconfig_pb2.flag_permission.Name(flag.permission)} | "
          f"{aconfig_pb2.flag_state.Name(flag.state)}",
      )
      return static_val
    else:
      logging.info(f"Flag {flag_name} is READ_WRITE. Querying device.")
      return self._get_device_boolean(flag_name, static_val)

  def _get_device_boolean(
      self, flag_name: str, default_value: bool = False
  ) -> bool:
    if self._android_device is None:
      logging.warning(
          f"No device provided. Using default value {default_value} for"
          f" {flag_name}."
      )
      return default_value
    build_version_sdk = self._android_device.build_info.get(
        "build_version_sdk", ""
    )
    if build_version_sdk.isdigit() and int(build_version_sdk) < 36:
      logging.info(
          f"SDK version {build_version_sdk} is less than 36(B). Using default"
          f" value {default_value} for {flag_name}."
      )
      return default_value

    build_type = self._android_device.build_info.get("build_type")
    if build_type == "user":
      # Use the default value on user builds because aflags requires root permission
      logging.info(
          f"User build detected. Using default value {default_value} for"
          f" {flag_name}."
      )
      return default_value

    # Query flag with aflags and grep, the rw flag should always exist.
    stdout = (
        self._android_device.adb.shell(
            f"su root aflags list | grep '^{flag_name} '"
        )
        .decode("utf-8")
        .strip()
    )

    target_flag = aflags_feature_flag.AFlagsFeatureFlag(stdout)
    logging.info(f"Read flag value from device: {flag_name}: {stdout}")
    return (
        target_flag.current_state
        == aflags_feature_flag.AFlagsFeatureFlag.State.ENABLED
    )
