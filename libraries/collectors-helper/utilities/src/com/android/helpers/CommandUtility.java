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

package com.android.helpers;

import androidx.annotation.VisibleForTesting;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;

import java.io.IOException;

/** A utility class for executing shell commands. */
public final class CommandUtility {
    public static final int BUFFER_SIZE = 1024;

    private CommandUtility() {}

    private static UiDevice sDevice;

    /** Execute a shell command and return an output {@code String}. */
    public static String executeShellCommand(String command) throws IOException {
        return getDevice().executeShellCommand(command);
    }

    /** Returns the {@link UiDevice} under test. */
    private static UiDevice getDevice() {
        if (sDevice == null) {
            sDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        }
        return sDevice;
    }

    @VisibleForTesting
    public static void setDevice(UiDevice uiDevice) {
        sDevice = uiDevice;
    }
}
