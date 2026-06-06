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

import os
import subprocess
import re
import json
import requests

_PROD_HOST = 'results.api.luci.app'
_RESULTDB_SCOPE = "https://www.googleapis.com/auth/userinfo.email"

class ResultDBClient:
    """A thin wrapper around ResultDB pRPC API."""

    def __init__(self, token=None):
        self._token = token or self.__refresh_user_token()

    def __refresh_user_token(self):
        user = os.environ.get("USER")
        if not user:
            raise ValueError("USER environment variable not set")
        user_email = f"{user}@google.com"
        return self.__get_oauth_token(user_email, _RESULTDB_SCOPE)

    def __get_oauth_token(self, email, scope):
        command = [
            "stubby",
            "call",
            "blade:sso",
            "CorpLogin.Exchange",
            "--proto2",
            (f'target {{ name: "{email}" }} target_credential'
                f'{{ type: OAUTH2_TOKEN oauth2_attributes {{ scope: "{scope}" }} }}')
        ]
        try:
            result = subprocess.run(command, capture_output=True, text=True, check=True)
            output = result.stdout
            match = re.search(r'oauth2_token: "(.*)"', output)
            if match:
                return match.group(1)
            else:
                raise ValueError(f"Error: Could not extract token from output:\n{output}")
        except subprocess.CalledProcessError as exception:
            print(f"Please ensure GCERT is done! Error running stubby command: {exception}. "
                  f"Output: {exception.stderr}")
            raise exception
        except Exception as exception:
            print(f"An unexpected error occurred: {exception}")
            raise exception

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_val, exc_tb):
        pass

    def _call_prpc(self, method, payload):
        url = f"https://{_PROD_HOST}/prpc/luci.resultdb.v1.ResultDB/{method}"
        headers = {
            "Authorization": f"Bearer {self._token}",
            "Accept": "application/json",
            "Content-Type": "application/json"
        }
        response = requests.post(url, headers=headers, json=payload)
        response.raise_for_status()

        text = response.text
        if text.startswith(")]}'\n"):
            text = text[5:]
        return json.loads(text)

    def _format_invocation_id(self, invocation_id):
        if invocation_id.startswith("I") or invocation_id.startswith("i"):
            if not invocation_id.startswith("ants-"):
                return f"ants-{invocation_id.lower()}"
        return invocation_id.lower()

    def query_artifacts(self, invocation_id, artifact_id_regexp, page_size=100, page_token=None, auto_paginate=False):
        """Fetches artifacts for a given invocation, supporting pagination."""
        formatted_id = self._format_invocation_id(invocation_id)

        all_artifacts = []
        current_token = page_token

        while True:
            payload = {
                "invocations": [f"invocations/{formatted_id}"],
                "predicate": {
                    "artifactIdRegexp": artifact_id_regexp
                },
                "pageSize": page_size
            }
            if current_token:
                payload["pageToken"] = current_token

            res = self._call_prpc("QueryArtifacts", payload)
            artifacts = res.get("artifacts", [])

            if not auto_paginate:
                return res

            all_artifacts.extend(artifacts)
            current_token = res.get("nextPageToken")
            if not current_token:
                break

        return {"artifacts": all_artifacts}

    def query_test_results(self, invocation_id, test_id_regexp=None, page_size=1000, page_token=None, auto_paginate=False):
        """Fetches test results for a given invocation, supporting pagination."""
        formatted_id = self._format_invocation_id(invocation_id)

        all_results = []
        current_token = page_token

        while True:
            payload = {
                "invocations": [f"invocations/{formatted_id}"],
                "pageSize": page_size
            }
            if current_token:
                payload["pageToken"] = current_token
            if test_id_regexp:
                payload["predicate"] = {
                    "testIdRegexp": test_id_regexp
                }

            res = self._call_prpc("QueryTestResults", payload)
            test_results = res.get("testResults", [])

            if not auto_paginate:
                return res

            all_results.extend(test_results)
            current_token = res.get("nextPageToken")
            if not current_token:
                break

        return all_results
