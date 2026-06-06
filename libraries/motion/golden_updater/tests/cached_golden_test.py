# Copyright 2026, The Android Open Source Project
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
#

import unittest
import os
import tempfile
import shutil
import json
from unittest.mock import patch
from impl.models.cached_golden import CachedGolden

class CachedGoldenTest(unittest.TestCase):

    def setUp(self):
        self.temp_dir = tempfile.mkdtemp()
        self.local_file = os.path.join(self.temp_dir, "test.json")
        self.data = {
            "//metadata": {
                "result": "PASSED",
                "goldenRepoPath": "repo/path",
                "goldenIdentifier": "id",
                "testClassName": "Class",
                "testMethodName": "Method",
                "deviceLocalPath": "/sdcard/path"
            },
            "actual_data": "value"
        }
        with open(self.local_file, "w") as f:
            json.dump(self.data, f)

    def tearDown(self):
        shutil.rmtree(self.temp_dir)

    def test_metadata_extraction(self):
        cg = CachedGolden("remote/file", self.local_file)
        self.assertEqual(cg.result, "PASSED")
        self.assertEqual(cg.golden_repo_path, "repo/path")
        self.assertEqual(cg.golden_identifier, "id")
        self.assertEqual(cg.test_class_name, "Class")
        self.assertEqual(cg.test_method_name, "Method")
        self.assertEqual(cg.device_local_path, "/sdcard/path")

    def test_metadata_removal_from_file(self):
        CachedGolden("remote/file", self.local_file)
        with open(self.local_file, "r") as f:
            updated_data = json.load(f)
        self.assertNotIn("//metadata", updated_data)
        self.assertEqual(updated_data["actual_data"], "value")

    @patch.dict(os.environ, {"ANDROID_BUILD_TOP": "/tmp/fake_top"})
    @patch("os.path.exists")
    def test_metadata_extraction_with_migration(self, mock_exists):
        # Scenario: Metadata says .motion.json, but only .json exists in repo
        self.data["//metadata"]["goldenRepoPath"] = "assets/test.motion.json"
        with open(self.local_file, "w") as f:
            json.dump(self.data, f)

        def exists_side_effect(path):
            if path == "/tmp/fake_top/assets/test.motion.json":
                return False
            if path == "/tmp/fake_top/assets/test.json":
                return True
            return False

        mock_exists.side_effect = exists_side_effect

        cg = CachedGolden("remote/file", self.local_file)
        self.assertEqual(cg.target_repo_path, "assets/test.motion.json")
        self.assertEqual(cg.golden_repo_path, "assets/test.json")


    @patch.dict(os.environ, {"ANDROID_BUILD_TOP": "/tmp/fake_top"})
    @patch("os.path.exists")
    def test_metadata_extraction_with_upgrade(self, mock_exists):
        # Scenario: Metadata says .json, both .json and .motion.json exist.
        # We should upgrade target_repo_path to .motion.json but KEEP golden_repo_path as .json.
        self.data["//metadata"]["goldenRepoPath"] = "assets/test.json"
        with open(self.local_file, "w") as f:
            json.dump(self.data, f)

        def exists_side_effect(path):
            if path == "/tmp/fake_top/assets/test.json":
                return True
            if path == "/tmp/fake_top/assets/test.motion.json":
                return True
            return False

        mock_exists.side_effect = exists_side_effect

        cg = CachedGolden("remote/file", self.local_file)
        self.assertEqual(cg.target_repo_path, "assets/test.motion.json")
        self.assertEqual(cg.golden_repo_path, "assets/test.json")

    @patch.dict(os.environ, {"ANDROID_BUILD_TOP": "/tmp/fake_top"})
    @patch("os.path.exists")
    def test_metadata_extraction_with_risky_paths(self, mock_exists):
        # Scenario: Path contains ".json" in directory name
        self.data["//metadata"]["goldenRepoPath"] = "assets/json_tests/my_test.json"
        with open(self.local_file, "w") as f:
            json.dump(self.data, f)

        def exists_side_effect(path):
            if path == "/tmp/fake_top/assets/json_tests/my_test.json":
                return True
            if path == "/tmp/fake_top/assets/json_tests/my_test.motion.json":
                return True
            return False

        mock_exists.side_effect = exists_side_effect

        cg = CachedGolden("remote/file", self.local_file)
        # Should NOT affect the directory name
        self.assertEqual(cg.target_repo_path, "assets/json_tests/my_test.motion.json")
        self.assertEqual(cg.golden_repo_path, "assets/json_tests/my_test.json")
if __name__ == "__main__":
    unittest.main()
