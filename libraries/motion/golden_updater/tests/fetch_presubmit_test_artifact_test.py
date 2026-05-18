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
from unittest.mock import patch, MagicMock
from impl.downloaders.fetch_presubmit_test_artifact import FetchPresubmitTestArtifacts

class FetchPresubmitTestArtifactsTest(unittest.TestCase):

    def setUp(self):
        self.invocation_id = "I123"
        self.download_dir = "/tmp/artifacts"

        # Patch ResultDBClient and __create_download_directory during init
        with patch("impl.downloaders.fetch_presubmit_test_artifact.ResultDBClient"), \
             patch.object(FetchPresubmitTestArtifacts, "_FetchPresubmitTestArtifacts__create_download_directory"):
            self.fetcher = FetchPresubmitTestArtifacts(self.invocation_id, self.download_dir)

    def test_list_presubmit_test_artifacts_success(self):
        mock_client = MagicMock()
        self.fetcher._resultdb_client = mock_client
        mock_client.__enter__.return_value = mock_client

        artifact = {
            "resultId": "res1",
            "testId": "com.test.MyTest#testMethod",
            "artifactId": "output.motion.json",
            "fetchUrl": "http://url1"
        }

        mock_client.query_artifacts.return_value = {
            "artifacts": [artifact],
            "nextPageToken": "token2"
        }
        mock_client.query_test_results.return_value = {
            "testResults": [
                {
                    "resultId": "res1",
                    "testId": "com.test.MyTest#testMethod",
                    "status": "PASS"
                }
            ]
        }

        # Mock _fetch_status_for_artifact to avoid actual network calls in unit test
        with patch.object(self.fetcher, "_fetch_status_for_artifact") as mock_fetch_status:
            mock_fetch_status.return_value = "PASS"
            res = self.fetcher.list_presubmit_test_artifacts()

            self.assertEqual(res["nextPageToken"], "token2")
            self.assertEqual(res["tests"][0]["status"], "PASS")
            mock_fetch_status.assert_called_with(mock_client, artifact)

    def test_list_presubmit_test_artifacts_new_convention(self):
        mock_client = MagicMock()
        self.fetcher._resultdb_client = mock_client
        mock_client.__enter__.return_value = mock_client

        artifact = {
            "resultId": "res1",
            "testId": "com.test.MyTest#testMethod",
            "artifactId": "some/path/test.motion.actual_123.json",
            "fetchUrl": "http://url1"
        }

        mock_client.query_artifacts.return_value = {
            "artifacts": [artifact],
            "nextPageToken": None
        }

        with patch.object(self.fetcher, "_fetch_status_for_artifact") as mock_fetch_status:
            mock_fetch_status.return_value = "PASS"
            self.fetcher.list_presubmit_test_artifacts()
            # Verify the rid (resource id) was correctly extracted by checking the internal dict
            self.assertIn("test", self.fetcher._artifacts_dict)

    def test_get_test_statuses(self):
        self.fetcher._test_statuses = {"MyTest#testMethod": "PASS"}
        statuses = self.fetcher.get_test_statuses()
        self.assertEqual(statuses, {"MyTest#testMethod": "PASS"})

    @patch("impl.downloaders.fetch_presubmit_test_artifact.requests")
    def test_download_artifact(self, mock_requests):
        mock_response = MagicMock()
        mock_response.iter_content.return_value = [b"data"]
        mock_requests.get.return_value = mock_response

        self.fetcher._artifacts_dict = {
            "res1": [
                {"artifactId": "file.json", "fetchUrl": "http://url"}
            ]
        }

        # Directly test __download_artifact to avoid threading complexity in unit test if possible,
        # or just test the public method which uses it.
        with patch("os.makedirs"), patch("builtins.open", unittest.mock.mock_open()):
            artifacts = self.fetcher.download_presubmit_test_artifact_for_result_id("res1")
            self.assertEqual(len(artifacts), 1)
            self.assertIn("res1", self.fetcher._results_with_artifacts_downloaded)


    def test_list_presubmit_test_artifacts_robust_rid_extraction(self):
        mock_client = MagicMock()
        self.fetcher._resultdb_client = mock_client
        mock_client.__enter__.return_value = mock_client

        # Case 1: .actual in package name
        artifact_actual_in_pkg = {
            "artifactId": "com.pkg.actual.Test.actual_123.json",
            "fetchUrl": "http://url1"
        }
        # Case 2: .motion.actual in package name
        artifact_motion_actual_in_pkg = {
            "artifactId": "com.pkg.motion.actual.Test.motion.actual_456.json",
            "fetchUrl": "http://url2"
        }
        # Case 3: legacy .motion.json
        artifact_legacy = {
            "artifactId": "com.pkg.Test.motion.json",
            "fetchUrl": "http://url3"
        }

        mock_client.query_artifacts.return_value = {
            "artifacts": [artifact_actual_in_pkg, artifact_motion_actual_in_pkg, artifact_legacy],
            "nextPageToken": None
        }

        with patch.object(self.fetcher, "_fetch_status_for_artifact") as mock_fetch_status:
            mock_fetch_status.return_value = "PASS"
            self.fetcher.list_presubmit_test_artifacts()

            self.assertIn("com.pkg.actual.Test", self.fetcher._artifacts_dict)
            self.assertIn("com.pkg.motion.actual.Test", self.fetcher._artifacts_dict)
            self.assertIn("com.pkg.Test", self.fetcher._artifacts_dict)
if __name__ == "__main__":
    unittest.main()
