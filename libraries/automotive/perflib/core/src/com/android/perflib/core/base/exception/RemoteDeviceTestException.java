/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.perflib.core.base.exception;

import com.android.tradefed.result.TestDescription;
import com.android.tradefed.result.TestResult;

import java.util.Map;

/** Exception thrown when a test executing on a remote device fails. */
public class RemoteDeviceTestException extends RuntimeException {

    public RemoteDeviceTestException(Map<TestDescription, TestResult> failures) {
        super(formatMessage(failures));
    }

    private static String formatMessage(Map<TestDescription, TestResult> failures) {
        StringBuilder sb = new StringBuilder("Device test(s) failed:");
        for (Map.Entry<TestDescription, TestResult> entry : failures.entrySet()) {
            String testInfo = entry.getKey().toString();
            String stacktrace = "No remote stacktrace available";
            if (entry.getValue() != null && entry.getValue().getStackTrace() != null) {
                stacktrace = entry.getValue().getStackTrace();
            }
            sb.append("\n  ").append(testInfo).append(": ").append(stacktrace);
        }
        return sb.toString();
    }
}
