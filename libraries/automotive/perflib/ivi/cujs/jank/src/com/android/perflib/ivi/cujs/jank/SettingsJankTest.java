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
package com.android.perflib.ivi.cujs.jank;

import com.android.perflib.core.base.InstrumentationPerfTest;
import com.android.tradefed.device.DeviceNotAvailableException;

import java.util.Collections;

/** Performance test for Jank CUJ. */
public class SettingsJankTest extends InstrumentationPerfTest {

    private static final String DEVICE_TEST_PACKAGE = "android.platform.test.scenario.settings";
    private static final String DEVICE_TEST_CLASS_NAME =
            "android.platform.test.scenario.settings.ScrollInAppMicrobenchmark";
    private static final String DEVICE_TEST_METHOD_NAME = "testScrollForwardAndBackward";

    @Override
    public void triggerCuj() throws DeviceNotAvailableException {
        runDeviceTest(
                DEVICE_TEST_PACKAGE,
                DEVICE_TEST_CLASS_NAME,
                DEVICE_TEST_METHOD_NAME,
                /* instrumentationArgs= */ Collections.emptyMap());
    }
}
