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

import android.util.Log;

import com.google.errorprone.annotations.FormatMethod;
import com.google.errorprone.annotations.FormatString;

import java.util.logging.Level;

/** A utility class for logging messages through logcat. */
public final class LoggingUtility {
    private LoggingUtility() {}

    /**
     * Log a formatted message.
     *
     * @param level the logging level
     * @param tag the log tag
     * @param messageFormat the message format string
     * @param args the format arguments
     */
    @FormatMethod
    public static void logFormat(
            Level level, String tag, @FormatString String messageFormat, Object... args) {
        log(level, tag, String.format(messageFormat, args));
    }

    /**
     * Log a message.
     *
     * @param level the logging level
     * @param tag the log tag
     * @param message the message to log
     */
    public static void log(Level level, String tag, String message) {
        if (Level.FINEST.equals(level) || Level.FINER.equals(level)) {
            Log.v(tag, message);
        } else if (Level.FINE.equals(level)) {
            Log.d(tag, message);
        } else if (Level.INFO.equals(level)) {
            Log.i(tag, message);
        } else if (Level.WARNING.equals(level)) {
            Log.w(tag, message);
        } else if (Level.SEVERE.equals(level)) {
            Log.e(tag, message);
        } else {
            log(Level.SEVERE, tag, String.format("Unsupported log level: %s", level));
            log(Level.SEVERE, tag, message);
        }
    }

    /**
     * Log a message with an exception.
     *
     * @param level the logging level
     * @param tag the log tag
     * @param message the message to log
     * @param exception the exception to log
     */
    public static void log(Level level, String tag, String message, Exception exception) {
        if (Level.FINEST.equals(level) || Level.FINER.equals(level)) {
            Log.v(tag, message, exception);
        } else if (Level.FINE.equals(level)) {
            Log.d(tag, message, exception);
        } else if (Level.INFO.equals(level)) {
            Log.i(tag, message, exception);
        } else if (Level.WARNING.equals(level)) {
            Log.w(tag, message, exception);
        } else if (Level.SEVERE.equals(level)) {
            Log.e(tag, message, exception);
        } else {
            log(Level.SEVERE, tag, String.format("Unsupported log level: %s", level));
            log(Level.SEVERE, tag, message, exception);
        }
    }
}
