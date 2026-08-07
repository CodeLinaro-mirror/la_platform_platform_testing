/*
 * Copyright (C) 2018 The Android Open Source Project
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

import java.util.Map;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Interface for metric collection helpers.
 *
 * <p>Implementing classes are responsible for collecting specific types of metrics (e.g., jank,
 * memory, cpu) during a test run. The lifecycle typically involves calling {@link
 * #startCollecting()} before the test block, and {@link #getMetrics()} and {@link
 * #stopCollecting()} after.
 *
 * @param <T> The type of the metric values (typically Double, Long, or String).
 */
public interface ICollectorHelper<T> {

    /** This method will have setup to start collecting the metrics. */
    boolean startCollecting();

    /**
     * This method will take args which passes an identifier for the helper.
     * The default implementation is to invoke {@link #startCollecting()} directly.
     */
    default boolean startCollecting(String id) {
        return startCollecting();
    }

    /**
     * This method will have setup to start collecting the metrics. The default implementation is to
     * invoke {@link #startCollecting()} directly. To apply the filters, must overload this method
     * and use the filters.
     *
     * @param filters a filter which is used to filter unwanted metrics.
     */
    default boolean startCollecting(Function<String, Boolean> filters) {
        return startCollecting();
    }

    /**
     * This method will retrieve the metrics.
     */
    Map<String, T> getMetrics();

    /** This method will do the tear down to stop collecting the metrics. */
    boolean stopCollecting();

    /** Execute a shell {@code command} against the device under test. */
    default String executeShellCommand(String command) throws Exception {
        throw new UnsupportedOperationException("Not implemented");
    }

    /** Execute a blocking shell {@code command} against the device under test. */
    default byte[] executeShellCommandBlocking(String command) throws Exception {
        throw new UnsupportedOperationException("Not implemented");
    }

    /** Log a formatted message at the provided {@code level}. */
    @FormatMethod
    default void logFormat(Level level, @FormatString String messageFormat, Object... args) {}

    /** Log a {@code message} at the provided {@code level}. */
    default void log(Level level, String message) {}

    /** Log a {@code message} and {@code Exception} at the provided {@code level}. */
    default void log(Level level, String message, Exception exception) {}
}
