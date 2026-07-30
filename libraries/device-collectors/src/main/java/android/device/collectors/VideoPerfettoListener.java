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
package android.device.collectors;

import android.device.collectors.annotations.OptionClass;

/**
 * A {@link PerfettoListener} that can be configured independently via its alias
 * "video-perfetto-collector". This is particularly useful for capturing a heavy Perfetto trace
 * (like video) strictly during an extra artifact collection iteration.
 */
@OptionClass(alias = "video-perfetto-collector")
public class VideoPerfettoListener extends PerfettoListener {
    public VideoPerfettoListener() {
        super();
    }
}
