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

package android.platform.test.flag.junit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.platform.test.flag.util.Flag;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Unit tests for {@link DeviceTestResourceFlags}. */
@RunWith(JUnit4.class)
public final class DeviceTestResourceFlagsTest {

    @Test
    public void isStaticAconfigPbEnabled_returnsTrue() {
        assertTrue(DeviceTestResourceFlags.isStaticAconfigPbEnabled());
    }

    @Test
    public void getBoolean_staticReadOnlyFlagEnabled_returnsTrue() throws Exception {
        assertTrue(
                DeviceTestResourceFlags.getBoolean(
                        Flag.createFlag("com.android.test.readonly_enabled_flag")));
    }

    @Test
    public void getBoolean_staticReadOnlyFlagDisabled_returnsFalse() throws Exception {
        assertFalse(
                DeviceTestResourceFlags.getBoolean(
                        Flag.createFlag("com.android.test.readonly_disabled_flag")));
    }

    @Test
    public void getBoolean_flagNotDefined_returnsFalse() throws Exception {
        assertFalse(
                DeviceTestResourceFlags.getBoolean(
                        Flag.createFlag("com.android.test.non_existent_flag")));
    }

    @Test
    public void getBoolean_staticReadWriteFlagEnabled_returnsFalseDueToMissingPackage()
            throws Exception {
        // Since com.android.test is not a real installed package on the device,
        // getFlagBooleanViaPublicApi will fail to load the package and return false.
        assertFalse(
                DeviceTestResourceFlags.getBoolean(
                        Flag.createFlag("com.android.test.readwrite_enabled_flag")));
    }

    @Test
    public void getBoolean_staticReadWriteFlagDisabled_returnsFalseDueToMissingPackage()
            throws Exception {
        assertFalse(
                DeviceTestResourceFlags.getBoolean(
                        Flag.createFlag("com.android.test.readwrite_disabled_flag")));
    }
}
