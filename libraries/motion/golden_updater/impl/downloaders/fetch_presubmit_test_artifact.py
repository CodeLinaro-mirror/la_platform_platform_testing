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

import os
import threading
import shutil
import requests
import re
import json
from concurrent.futures import ThreadPoolExecutor
from impl.utils.resultdb_client import ResultDBClient

class FetchPresubmitTestArtifacts:

    def __init__(self, invocation_id, artifacts_download_dir):
        self._invocation_id = invocation_id
        self._results_with_artifacts_downloaded = set()
        self._artifacts_download_dir = artifacts_download_dir
        self.__create_download_directory()
        self._resultdb_client = ResultDBClient()
        self._artifacts_dict = {} # result_id -> list of Artifact objects
        self._result_id_to_test_id = {} # result_id -> test_id
        self._test_name_to_result_id = {}
        self._test_statuses = {} # display_name -> status

        # Performance optimizations
        self._http_session = requests.Session()
        self._lock = threading.Lock()

    def __create_download_directory(self):
        try:
            if os.path.exists(self._artifacts_download_dir):
                shutil.rmtree(self._artifacts_download_dir)
            os.makedirs(self._artifacts_download_dir)
        except OSError as exception:
            print(f"Error creating/deleting directory "
                  f"{self._artifacts_download_dir}: {exception}")
            raise exception

    def list_presubmit_test_artifacts(self, page_token=None, page_size=10):
        '''Fetches test artifacts and statuses using ResultDB incrementally and in parallel.'''

        # Prioritize .motion.actual.json but keep .actual format for backward compatibility
        regex = r'.*\.((motion\.)?actual_?[0-9]*\.(json|mp4|zip)|motion\.json)(\.gz)?'

        try:
            with self._resultdb_client as client:
                print(f"[ResultDB] Querying artifacts (page_token={page_token})...")
                res = client.query_artifacts(self._invocation_id, regex, page_size=page_size, page_token=page_token, auto_paginate=False)
                artifacts = res.get("artifacts", [])
                next_page_token = res.get("nextPageToken")

                new_artifacts = []
                for a in artifacts:
                    artifact_id_path = a.get("artifactId", "")
                    # Extract identifying part of the filename
                    base_name = os.path.basename(artifact_id_path)
                    if ".motion.actual" in base_name:
                        rid = base_name.rsplit(".motion.actual", 1)[0]
                    elif ".actual" in base_name:
                        rid = base_name.rsplit(".actual", 1)[0]
                    else:
                        rid = base_name.rsplit(".motion.json", 1)[0]

                    with self._lock:
                        if rid not in self._artifacts_dict:
                            self._artifacts_dict[rid] = []
                            new_artifacts.append(a)
                        self._artifacts_dict[rid].append(a)

                # Fetch statuses in parallel
                results_data = []
                with ThreadPoolExecutor(max_workers=8) as executor:
                    futures = {executor.submit(self._process_new_artifact, client, a): a for a in new_artifacts}
                    for future in futures:
                        try:
                            result = future.result()
                            if result:
                                results_data.append(result)
                        except Exception as e:
                            print(f"Error in parallel status fetch: {e}")

                # Sort results_data by testname for a consistent UI
                results_data.sort(key=lambda x: x["testname"])

                return {
                    "tests": results_data,
                    "nextPageToken": next_page_token
                }

        except Exception as e:
            print(f"Error in incremental fetch: {e}")
            return {"tests": [], "nextPageToken": None}

    def _process_new_artifact(self, client, artifact):
        """Processes a single new artifact: gets status and initializes state."""
        artifact_id_path = artifact.get("artifactId", "")
        base_name = os.path.basename(artifact_id_path)
        if ".motion.actual" in base_name:
            rid = base_name.rsplit(".motion.actual", 1)[0]
        elif ".actual" in base_name:
            rid = base_name.rsplit(".actual", 1)[0]
        else:
            rid = base_name.rsplit(".motion.json", 1)[0]

        # Fetch status (might download metadata)
        status = self._fetch_status_for_artifact(client, artifact)

        display_name = rid
        if display_name.startswith("sandbox-"):
            display_name = display_name[8:]

        # Handle duplicate display names
        original_display_name = display_name
        count = 1
        with self._lock:
            while display_name in self._test_name_to_result_id:
                display_name = f"{original_display_name} (Retry {count})"
                count += 1

            self._test_name_to_result_id[display_name] = rid
            self._test_statuses[display_name] = status

        return {"testname": display_name, "status": status}

    def _fetch_status_for_artifact(self, client, artifact):
        """Tries to find the status for a specific artifact by querying ResultDB."""
        artifact_id_path = artifact.get("artifactId", "")
        base_name = os.path.basename(artifact_id_path)
        if ".motion.actual" in base_name:
            rid = base_name.rsplit(".motion.actual", 1)[0]
        elif ".actual" in base_name:
            rid = base_name.rsplit(".actual", 1)[0]
        else:
            rid = base_name.rsplit(".motion.json", 1)[0]

        search_term = rid
        if search_term.startswith("sandbox-"):
            search_term = search_term[8:]

        # Metadata-driven lookup for JSON files
        if ".json" in artifact_id_path:
            try:
                fetch_url = artifact.get("fetchUrl")
                if fetch_url:
                    # Session pooling + timeout
                    response = self._http_session.get(fetch_url, stream=True, timeout=10)
                    response.raise_for_status()

                    content = response.content
                    if artifact_id_path.endswith(".gz"):
                        import gzip
                        content = gzip.decompress(content)

                    data = json.loads(content)
                    metadata = data.get("//metadata", {})
                    real_class = metadata.get("testClassName")
                    real_method = metadata.get("testMethodName")

                    if real_class and real_method:
                        pattern = f"{re.escape(real_class)}.*{re.escape(real_method)}"
                        res = client.query_test_results(self._invocation_id, test_id_regexp=f".*{pattern}.*", page_size=1, auto_paginate=False)
                        test_results = res.get("testResults", [])
                        if test_results:
                            return test_results[0].get("status", "UNKNOWN")
            except Exception as e:
                # Log but continue to fallback
                pass

        # Fallback to split-based matching
        parts = search_term.split("_")
        potential_terms = [search_term]
        if len(parts) > 1:
            for i in range(1, len(parts)):
                class_part = "_".join(parts[:i])
                method_part = "_".join(parts[i:])
                potential_terms.append(f"{re.escape(class_part)}.*{re.escape(method_part)}")
            for i in range(1, min(4, len(parts))):
                potential_terms.append(re.escape("_".join(parts[-i:])))

        for term in potential_terms:
            try:
                res = client.query_test_results(self._invocation_id, test_id_regexp=f".*{term}.*", page_size=1, auto_paginate=False)
                test_results = res.get("testResults", [])
                if test_results:
                    return test_results[0].get("status", "UNKNOWN")
            except Exception:
                pass

        return "UNKNOWN"

    def get_test_statuses(self):
        return self._test_statuses

    def get_result_id_from_test_name(self, test_name):
        return self._test_name_to_result_id.get(test_name)

    def download_presubmit_test_artifact_for_test_name(self, test_name):
        result_id = self.get_result_id_from_test_name(test_name)
        if not result_id:
            return []
        return self.download_presubmit_test_artifact_for_result_id(result_id)

    def download_presubmit_test_artifact_for_result_id(self, result_id):
        if result_id in self._results_with_artifacts_downloaded:
            return self._artifacts_dict.get(result_id, [])

        artifacts = self._artifacts_dict.get(result_id, [])
        threads = []
        for artifact in artifacts:
            url = artifact.get("fetchUrl")
            artifact_name = artifact.get("artifactId")
            save_path = os.path.join(result_id, artifact_name)

            t = threading.Thread(target=self.__download_artifact, args=(url, save_path))
            t.start()
            threads.append(t)

        for t in threads:
            t.join()

        self._results_with_artifacts_downloaded.add(result_id)
        return artifacts

    def __download_artifact(self, url, save_path, api_client=requests):
        file_path = os.path.join(self._artifacts_download_dir, save_path)
        os.makedirs(os.path.dirname(file_path), exist_ok=True)
        try:
            response = api_client.get(url, stream=True)
            response.raise_for_status()
            with open(file_path, 'wb') as f:
                for chunk in response.iter_content(chunk_size=8192):
                    f.write(chunk)
        except Exception as e:
            print(f"Failed to download {url} to {file_path}: {e}")
