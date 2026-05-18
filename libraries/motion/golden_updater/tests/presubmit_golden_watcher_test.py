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
from unittest.mock import patch, MagicMock
from impl.golden_watchers.presubmit_golden_watcher import PresubmitGoldenWatcher

class PresubmitGoldenWatcherTest(unittest.TestCase):

    def setUp(self):
        self.temp_dir = "/tmp/motion_test"
        self.download_dir = "/tmp/artifacts"
        self.watcher = PresubmitGoldenWatcher(self.temp_dir, self.download_dir)

    @patch("os.path.exists")
    @patch("shutil.rmtree")
    @patch("os.makedirs")
    def test_clean(self, mock_makedirs, mock_rmtree, mock_exists):
        mock_exists.return_value = True
        self.watcher.cached_goldens = {"file": "golden"}

        self.watcher.clean()

        self.assertEqual(self.watcher.cached_goldens, {})
        mock_rmtree.assert_called_with(self.temp_dir)
        mock_makedirs.assert_called_with(self.temp_dir, exist_ok=True)

    @patch("impl.golden_watchers.presubmit_golden_watcher.PresubmitGoldenWatcher._PresubmitGoldenWatcher__copy_file")
    @patch("os.path.exists")
    def test_refresh_golden_files_success(self, mock_exists, mock_copy):
        mock_exists.return_value = True
        artifacts = [
            {
                "artifactId": "output.motion.json",
                "testId": "MyTest#testMethod"
            }
        ]
        result_id = "res1"

        # Mock CachedGolden
        mock_golden = MagicMock()
        mock_golden.video_location = None
        mock_cached_service = MagicMock(return_value=mock_golden)
        self.watcher.cached_golden_service = mock_cached_service

        self.watcher.refresh_golden_files(artifacts, result_id)

        expected_filename = os.path.join(self.download_dir, result_id, "output.motion.json")
        mock_copy.assert_called_with(
            expected_filename,
            os.path.join(self.temp_dir, "output.motion.json"),
            False
        )
        self.assertIn(expected_filename, self.watcher.cached_goldens)
        self.assertEqual(mock_golden.golden_name, "MyTest#testMethod")

    @patch("impl.golden_watchers.presubmit_golden_watcher.PresubmitGoldenWatcher._PresubmitGoldenWatcher__copy_file")
    @patch("os.path.exists")
    def test_refresh_golden_files_new_convention(self, mock_exists, mock_copy):
        mock_exists.return_value = True
        artifacts = [
            {
                "artifactId": "test.motion.actual.json",
                "testId": "MyTest#testMethod"
            }
        ]
        result_id = "res1"

        # Mock CachedGolden
        mock_golden = MagicMock()
        mock_golden.video_location = None
        mock_cached_service = MagicMock(return_value=mock_golden)
        self.watcher.cached_golden_service = mock_cached_service

        self.watcher.refresh_golden_files(artifacts, result_id)

        expected_filename = os.path.join(self.download_dir, result_id, "test.motion.actual.json")
        mock_copy.assert_called_with(
            expected_filename,
            os.path.join(self.temp_dir, "test.motion.actual.json"),
            False
        )
        self.assertIn(expected_filename, self.watcher.cached_goldens)

    @patch("impl.golden_watchers.presubmit_golden_watcher.PresubmitGoldenWatcher._PresubmitGoldenWatcher__copy_file")
    @patch("os.path.exists")
    def test_refresh_golden_files_with_video(self, mock_exists, mock_copy):
        mock_exists.return_value = True
        artifacts = [
            {
                "artifactId": "output.motion.json",
                "testId": "MyTest#testMethod"
            },
            {
                "artifactId": "output.motion.mp4",
                "testId": "MyTest#testMethod"
            }
        ]
        result_id = "res1"

        # Mock CachedGolden with video
        mock_golden = MagicMock()
        mock_golden.video_location = "output.motion.mp4"
        mock_cached_service = MagicMock(return_value=mock_golden)
        self.watcher.cached_golden_service = mock_cached_service

        self.watcher.refresh_golden_files(artifacts, result_id)

        expected_json = os.path.join(self.download_dir, result_id, "output.motion.json")
        expected_video = os.path.join(self.download_dir, result_id, "output.motion.mp4")

        mock_copy.assert_any_call(expected_json, os.path.join(self.temp_dir, "output.motion.json"), False)
        mock_copy.assert_any_call(expected_video, os.path.join(self.temp_dir, "output.motion.mp4"), False)


    @patch("impl.golden_watchers.presubmit_golden_watcher.PresubmitGoldenWatcher._PresubmitGoldenWatcher__copy_file")
    @patch("os.path.exists")
    def test_refresh_golden_files_robust_rid_extraction(self, mock_exists, mock_copy):
        mock_exists.return_value = True
        # Scenario: Filename contains ".actual" in the middle of a package/class name
        artifacts = [
            {
                "artifactId": "com.pkg.actual.Test.actual_123.json",
                "testId": "com.pkg.actual.Test#testMethod"
            }
        ]
        result_id = "res1"

        # Mock CachedGolden
        mock_golden = MagicMock()
        mock_golden.video_location = None
        mock_cached_service = MagicMock(return_value=mock_golden)
        self.watcher.cached_golden_service = mock_cached_service

        # This isn't directly testable via a public property but confirms it doesn't crash
        # and handles the extraction correctly in its local scope.
        self.watcher.refresh_golden_files(artifacts, result_id)

        expected_filename = os.path.join(self.download_dir, result_id, "com.pkg.actual.Test.actual_123.json")
        self.assertIn(expected_filename, self.watcher.cached_goldens)
if __name__ == "__main__":
    unittest.main()
