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

import glob
import re
import os
import gzip
import shutil
import itertools
from impl.models.cached_golden import CachedGolden
from impl.golden_watchers.golden_watcher import GoldenWatcher


class PresubmitGoldenWatcher(GoldenWatcher):

    def __init__(self, temp_dir, artifacts_download_dir,
                 cached_golden_service=CachedGolden):
        self.temp_dir = temp_dir
        self.artifacts_download_dir = artifacts_download_dir
        self.cached_golden_service = cached_golden_service

        # name -> CachedGolden
        self.cached_goldens = {}

    def clean(self):
        self.cached_goldens = {}
        if os.path.exists(self.temp_dir):
            shutil.rmtree(self.temp_dir)
        os.makedirs(self.temp_dir, exist_ok=True)

    def refresh_golden_files(self, artifacts=None, result_id=None):
        """Refreshes golden files for a given result_id using downloaded artifacts.

        Args:
            artifacts: List of Artifact proto objects.
            result_id: The ResultDB result_id used for grouping.
        """
        if artifacts is None or result_id is None:
            return

        # Map artifact_id to its downloaded local path
        artifact_to_path = {}
        for artifact in artifacts:
            artifact_id = artifact.get("artifactId")
            local_path = os.path.join(self.artifacts_download_dir, result_id, artifact_id)
            if os.path.exists(local_path):
                artifact_to_path[artifact_id] = local_path

        # Find the .json file(s)
        json_artifacts = [a for a in artifacts if ".json" in a.get("artifactId", "")]

        for json_artifact in json_artifacts:
            artifact_id = json_artifact.get("artifactId")
            filename = artifact_to_path.get(artifact_id)
            if not filename:
                continue

            # Extract a friendly name from artifact_id or test_id if available
            # In ResultDB, artifact_id is often just "output.motion.actual.json"
            # We can use the base name of the test_id or artifact_id
            base_name = os.path.basename(artifact_id)
            if ".motion.actual" in base_name:
                golden_name = base_name.rsplit(".motion.actual", 1)[0]
            elif ".actual" in base_name:
                golden_name = base_name.rsplit(".actual", 1)[0]
            else:
                golden_name = base_name.rsplit(".motion.json", 1)[0]

            # Use just the basename to avoid the "File name too long" [Errno 36] error.
            # ResultDB already appends a unique ID to the basename (e.g. .actual_123.json)
            base_artifact_name = os.path.basename(artifact_id)
            local_file = os.path.join(self.temp_dir, base_artifact_name)
            if local_file.endswith(".gz"):
                local_file = local_file.removesuffix(".gz")

            is_compressed = filename.endswith(".gz")
            self.__copy_file(filename, local_file, is_compressed)

            golden = self.cached_golden_service(filename, local_file)
            # We can set more metadata here if needed
            golden.golden_name = json_artifact.get("testId") # Full test name

            if golden.video_location:
                # Video location is typically specified in the json
                # We should find the corresponding mp4 or zip artifact
                # ResultDB grouping makes this easy: they share the same result_id

                # Try to find a matching mp4 or zip in the same result
                video_artifact_id = golden.video_location
                # If video_location is just a filename, try to find it in artifact_to_path
                video_filename = artifact_to_path.get(video_artifact_id)

                if not video_filename:
                    # Try matching by prefix if artifact_id is slightly different
                    base_video_name = os.path.basename(video_artifact_id)
                    for aid, apath in artifact_to_path.items():
                        if base_video_name in aid:
                            video_filename = apath
                            break

                if video_filename:
                    local_video_file = os.path.join(self.temp_dir, golden.video_location)
                    video_is_compressed = video_filename.endswith(".gz")
                    self.__copy_file(video_filename, local_video_file, video_is_compressed)

            self.cached_goldens[filename] = golden

    def __copy_file(self, source, target, is_compressed):
        os.makedirs(os.path.dirname(target), exist_ok=True)

        if is_compressed:
            with gzip.open(source, "rb") as f_in:
                with open(target, "wb") as f_out:
                    shutil.copyfileobj(f_in, f_out)
        else:
            shutil.copyfile(source, target)
