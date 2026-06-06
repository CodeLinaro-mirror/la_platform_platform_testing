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

"""Unit tests for aflags_feature_flag.py."""

import unittest

from android.platform.test.flag import aflags_feature_flag


class AFlagsFeatureFlagTest(unittest.TestCase):

  def test_parse_valid_string(self):
    flag_str = "com.example.flag1 enabled - default read-write system"
    flag = aflags_feature_flag.AFlagsFeatureFlag(flag_str)
    self.assertEqual(flag.flag_name, "com.example.flag1")
    self.assertEqual(
        flag.current_state,
        aflags_feature_flag.AFlagsFeatureFlag.State.ENABLED,
    )
    self.assertEqual(
        flag.pending_state,
        aflags_feature_flag.AFlagsFeatureFlag.State.NONE,
    )
    self.assertEqual(
        flag.setter,
        aflags_feature_flag.AFlagsFeatureFlag.Setter.DEFAULT,
    )
    self.assertEqual(
        flag.mutability,
        aflags_feature_flag.AFlagsFeatureFlag.Mutability.READ_WRITE,
    )
    self.assertEqual(flag.container, "system")

  def test_parse_valid_string_with_pending(self):
    flag_str = "com.example.flag1 disabled ->enabled local read-only system"
    flag = aflags_feature_flag.AFlagsFeatureFlag(flag_str)
    self.assertEqual(flag.flag_name, "com.example.flag1")
    self.assertEqual(
        flag.current_state,
        aflags_feature_flag.AFlagsFeatureFlag.State.DISABLED,
    )
    self.assertEqual(
        flag.pending_state,
        aflags_feature_flag.AFlagsFeatureFlag.State.ENABLED,
    )
    self.assertEqual(
        flag.setter,
        aflags_feature_flag.AFlagsFeatureFlag.Setter.LOCAL,
    )
    self.assertEqual(
        flag.mutability,
        aflags_feature_flag.AFlagsFeatureFlag.Mutability.READ_ONLY,
    )
    self.assertEqual(flag.container, "system")

  def test_parse_invalid_string_too_few_parts(self):
    flag_str = "com.example.flag1 enabled -"
    with self.assertRaises(ValueError):
      aflags_feature_flag.AFlagsFeatureFlag(flag_str)

  def test_parse_invalid_current_state(self):
    flag_str = "com.example.flag1 unknown - default read-write system"
    with self.assertRaises(ValueError):
      aflags_feature_flag.AFlagsFeatureFlag(flag_str)

  def test_parse_invalid_pending_state(self):
    flag_str = "com.example.flag1 enabled unknown default read-write system"
    with self.assertRaises(ValueError):
      aflags_feature_flag.AFlagsFeatureFlag(flag_str)

  def test_parse_invalid_mutability(self):
    flag_str = "com.example.flag1 enabled - default unknown system"
    with self.assertRaises(ValueError):
      aflags_feature_flag.AFlagsFeatureFlag(flag_str)

  def test_str_representation(self):
    flag_str = "com.example.flag1 enabled - default read-write system"
    flag = aflags_feature_flag.AFlagsFeatureFlag(flag_str)
    self.assertEqual(
        str(flag), "com.example.flag1\tenabled\t-\tdefault\tread-write\tsystem"
    )


if __name__ == "__main__":
  unittest.main()
