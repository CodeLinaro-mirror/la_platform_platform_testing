# Copyright 2025, The Android Open Source Project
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

import hashlib
import datetime
import json
import os

class CachedGolden:

    def __init__(self, remote_file, local_file, test_time=None):
        self.id = hashlib.sha256(remote_file.encode("utf-8")).hexdigest()
        self.remote_file = remote_file
        self.local_file = local_file
        self.updated = False
        self.test_time = test_time or datetime.datetime.now().isoformat()
        self.golden_name = None
        # Checksum is the time the test data was loaded, forcing unique URLs
        # every time the golden is reloaded
        self.checksum = hashlib.sha256(self.test_time.encode("utf-8")).hexdigest()
        self._extract_metadata()

    def _extract_metadata(self):
        motion_golden_data = None
        with open(self.local_file, "r") as json_file:
            motion_golden_data = json.load(json_file)

        metadata = motion_golden_data.get("//metadata")
        if not metadata:
            raise ValueError(f"No metadata found in {self.local_file}")

        self.result = metadata["result"]

        # target_repo_path is what the library INTENDS to use (the upgrade target)
        self.target_repo_path = metadata["goldenRepoPath"]
        # golden_repo_path is what we will use for the "Expected" view (the current state)
        self.golden_repo_path = self.target_repo_path

        build_top = os.environ.get("ANDROID_BUILD_TOP")
        if build_top:
            full_target_path = os.path.join(build_top, self.target_repo_path)
            if not os.path.exists(full_target_path):
                # If metadata points to .motion.json but only .json exists, use .json for "Expected"
                if self.target_repo_path.endswith(".motion.json"):
                    legacy = self.target_repo_path.removesuffix(".motion.json") + ".json"
                    if os.path.exists(os.path.join(build_top, legacy)):
                        self.golden_repo_path = legacy
            # If target is .json but .motion.json exists, upgrade to .motion.json
            elif (self.target_repo_path.endswith(".json") and
                  not self.target_repo_path.endswith(".motion.json")):
                motion_variant = self.target_repo_path.removesuffix(".json") + ".motion.json"
                if os.path.exists(os.path.join(build_top, motion_variant)):
                    self.target_repo_path = motion_variant

        self.golden_identifier = metadata["goldenIdentifier"]
        self.test_class_name = metadata["testClassName"]
        self.test_method_name = metadata["testMethodName"]
        self.device_local_path = metadata["deviceLocalPath"]
        self.video_location = metadata.get("videoLocation")

        with open(self.local_file, "w") as json_file:
            del motion_golden_data["//metadata"]
            json.dump(motion_golden_data, json_file, indent=2)