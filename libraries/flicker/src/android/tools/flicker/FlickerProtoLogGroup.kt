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

package android.tools.flicker

import com.android.internal.protolog.ProtoLog
import com.android.internal.protolog.common.IProtoLogGroup

/**
 * Defines a specific ProtoLog group for Flicker logs.
 */
object FlickerProtoLogGroup : IProtoLogGroup {
    private var logToLogcat = true

    init {
        try {
            ProtoLog.registerLogGroupInProcess(this)
        } catch (e: Exception) {
            // ProtoLog might not be initialized or accessible (e.g., in host tests)
        }
    }

    override fun isEnabled() = true

    override fun isLogToLogcat() = logToLogcat

    override fun getTag() = "Flicker"

    override fun setLogToLogcat(logToLogcat: Boolean) {
        this.logToLogcat = logToLogcat
    }

    override fun name() = "FLICKER"

    override fun getId(): Int = name().hashCode()
}
