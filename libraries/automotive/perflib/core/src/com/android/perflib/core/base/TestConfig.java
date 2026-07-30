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
package com.android.perflib.core.base;

import com.android.tradefed.config.Option;
import com.android.tradefed.util.MultiMap;

import java.util.List;

/** Configuration object to programmatically override options in the performance test. */
public class TestConfig {

    @Option(name = "option", description = "Option overrides for the test.")
    protected MultiMap<String, String> mOptions = new MultiMap<>();

    /** Returns the list of values of the option override for the given key, or null if not set. */
    public List<String> getOption(String key) {
        return mOptions.get(key);
    }
}
