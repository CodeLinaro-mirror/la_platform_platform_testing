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

package android.platform.test.flag.junit.optimized;

/** Fake Flags class without FEATURE_FLAGS field (allow_impl_interface_removal = true). */
public class Flags {

    public static final String FLAG_FLAG_NAME_RW =
            "android.platform.test.flag.junit.optimized.flag_name_rw";
    public static final String FLAG_FLAG_NAME_RO =
            "android.platform.test.flag.junit.optimized.flag_name_ro";

    /** Optimized R/W flag (static field). */
    public static boolean flagNameRw() {
        return FeatureFlagsImpl.flagNameRw;
    }

    /** Optimized R/O flag (inline const). */
    public static boolean flagNameRo() {
        return true;
    }
}
