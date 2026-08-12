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
package com.android.perflib.ivi.helpers;

import com.android.helpers.AbstractJankCollectionHelper;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;

import com.google.errorprone.annotations.FormatMethod;
import com.google.errorprone.annotations.FormatString;

import java.io.IOException;
import java.util.logging.Level;

/**
 * Host-side helper for collecting jank metrics (gfxinfo) from a device.
 *
 * <p>Equivalent to the target-side JankCollectionHelper but runs on the host using ITestDevice.
 */
public class JankCollectionHelper extends AbstractJankCollectionHelper {

    private final ITestDevice mDevice;

    public JankCollectionHelper(ITestDevice device) {
        mDevice = device;
    }

    @Override
    public String executeShellCommand(String command) throws Exception {
        try {
            return mDevice.executeShellCommand(command);
        } catch (DeviceNotAvailableException e) {
            throw new IOException("Device not available during shell command execution", e);
        }
    }

    @Override
    public void log(Level level, String message) {
        if (level.intValue() >= Level.SEVERE.intValue()) {
            CLog.e(message);
        } else if (level.intValue() >= Level.WARNING.intValue()) {
            CLog.w(message);
        } else if (level.intValue() >= Level.INFO.intValue()) {
            CLog.i(message);
        } else if (level.intValue() >= Level.CONFIG.intValue()) {
            CLog.d(message);
        } else {
            CLog.v(message);
        }
    }

    @Override
    public void log(Level level, String message, Exception exception) {
        if (level.intValue() >= Level.SEVERE.intValue()) {
            CLog.e(message, exception);
        } else if (level.intValue() >= Level.WARNING.intValue()) {
            CLog.w(message, exception);
        } else if (level.intValue() >= Level.INFO.intValue()) {
            CLog.i(message, exception);
        } else if (level.intValue() >= Level.CONFIG.intValue()) {
            CLog.d(message, exception);
        } else {
            CLog.v(message);
            CLog.v(exception.toString());
        }
    }

    @Override
    @FormatMethod
    public void logFormat(Level level, @FormatString String messageFormat, Object... args) {
        if (level.intValue() >= Level.SEVERE.intValue()) {
            CLog.e(messageFormat, args);
        } else if (level.intValue() >= Level.WARNING.intValue()) {
            CLog.w(messageFormat, args);
        } else if (level.intValue() >= Level.INFO.intValue()) {
            CLog.i(messageFormat, args);
        } else if (level.intValue() >= Level.CONFIG.intValue()) {
            CLog.d(messageFormat, args);
        } else {
            CLog.v(messageFormat, args);
        }
    }
}
