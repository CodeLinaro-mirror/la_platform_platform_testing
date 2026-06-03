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

package android.tools.traces.component

import android.tools.traces.wm.Activity
import android.tools.traces.wm.WindowContainer

interface IWindowMatcher {
    fun or(other: IWindowMatcher): IWindowMatcher {
        return OrWindowMatcher(listOf(this, other))
    }

    /**
     * @param window to search
     * @return if any of the components matches [window]
     */
    fun windowMatchesAnyOf(window: WindowContainer): Boolean = windowMatchesAnyOf(listOf(window))

    /**
     * @param windows to search
     * @return if any of the [windows] fit the matching conditions of the matcher
     */
    fun windowMatchesAnyOf(windows: Collection<WindowContainer>): Boolean

    /**
     * @param activity to search
     * @return if any of the components matches [activity]
     */
    fun activityMatchesAnyOf(activity: Activity): Boolean = activityMatchesAnyOf(listOf(activity))

    /**
     * @param activities to search
     * @return if any of the components matches any of [activities]
     */
    fun activityMatchesAnyOf(activities: Collection<Activity>): Boolean

    /**
     * @return an identifier string that provides enough information to determine which activities
     *
     * ```
     *         the matcher is looking to match. Mostly used for debugging purposes in error messages
     * ```
     */
    fun toActivityIdentifier(): String

    /**
     * @return an identifier string that provides enough information to determine which windows the
     *
     * ```
     *         matcher is looking to match. Mostly used for debugging purposes in error messages.
     * ```
     */
    fun toWindowIdentifier(): String

    fun filterWindows(windows: Collection<WindowContainer>): Collection<WindowContainer> =
        windows.filter { windowMatchesAnyOf(it) }
}
