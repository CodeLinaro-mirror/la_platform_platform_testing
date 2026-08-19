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

package platform.test.motion.experimental.compose.impl

import android.os.Build

/** Helper for detecting the active test runtime environment. */
internal object Environment {
    /** Whether the test is running on a Cuttlefish virtual device. */
    val isCuttlefish
        get() = Build.BOARD == "cutf"

    /** Whether the test is running inside a Robolectric JVM environment. */
    val isRobolectric
        get() = Build.FINGERPRINT.contains("robolectric")
}
