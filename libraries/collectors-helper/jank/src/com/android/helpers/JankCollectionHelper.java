/*
 * Copyright (C) 2019 The Android Open Source Project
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

import com.google.errorprone.annotations.FormatMethod;
import com.google.errorprone.annotations.FormatString;

import java.io.IOException;
import java.util.logging.Level;

/** An {@link ICollectorHelper} for collecting jank metrics for all or a list of processes. */
public class JankCollectionHelper extends AbstractJankCollectionHelper {

    private static final String LOG_TAG = JankCollectionHelper.class.getSimpleName();

    @Override
    public String executeShellCommand(String command) throws IOException {
        return CommandUtility.executeShellCommand(command);
    }

    @Override
    public void log(Level level, String message) {
        LoggingUtility.log(level, LOG_TAG, message);
    }

    @Override
    public void log(Level level, String message, Exception exception) {
        LoggingUtility.log(level, LOG_TAG, message, exception);
    }

    @Override
    @FormatMethod
    public void logFormat(Level level, @FormatString String messageFormat, Object... args) {
        LoggingUtility.logFormat(level, LOG_TAG, messageFormat, args);
    }
}
