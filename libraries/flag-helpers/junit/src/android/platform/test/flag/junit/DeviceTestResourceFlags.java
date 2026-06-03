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

import android.aconfig.Aconfig;
import android.os.flagging.AconfigPackage;
import android.os.flagging.AconfigStorageReadException;
import android.platform.test.flag.util.Flag;
import android.platform.test.flag.util.FlagReadException;
import android.util.Log;

import com.android.modules.utils.build.SdkLevel;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Helper to load and resolve flags from {@code aconfig.pb} test resources on device. */
public class DeviceTestResourceFlags {
    private static final String TAG = "DeviceTestResourceFlags";
    private static final String ACONFIG_PB_FILE = "aconfig.pb";

    private static final Map<String, AconfigPackage> ACONFIG_PACKAGE = new ConcurrentHashMap<>();

    private static class Loader {
        private static final Map<String, Aconfig.parsed_flag> ACONFIG_PB_FLAGS = new HashMap<>();
        private static final boolean IS_STATIC_ACONFIG_PB_ENABLED;

        static {
            boolean enabled = false;
            try (InputStream stream =
                    DeviceTestResourceFlags.class
                            .getClassLoader()
                            .getResourceAsStream(ACONFIG_PB_FILE)) {
                if (stream != null) {
                    Aconfig.parsed_flags flags = Aconfig.parsed_flags.parseFrom(stream);
                    for (Aconfig.parsed_flag flag : flags.getParsedFlagList()) {
                        String fullFlagName =
                                String.format(
                                        Flag.ACONFIG_FULL_FLAG_FORMAT,
                                        flag.getPackage(),
                                        flag.getName());
                        ACONFIG_PB_FLAGS.put(fullFlagName, flag);
                    }
                    enabled = true;
                }
            } catch (IOException exception) {
                throw new FlagReadException(
                        "ALL_FLAGS", "Failed to read static flags from aconfig.pb", exception);
            }
            IS_STATIC_ACONFIG_PB_ENABLED = enabled;
        }
    }

    private DeviceTestResourceFlags() {}

    /** Returns whether the static aconfig.pb resource is loaded and enabled. */
    public static boolean isStaticAconfigPbEnabled() {
        return Loader.IS_STATIC_ACONFIG_PB_ENABLED;
    }

    /**
     * Gets the boolean value for the given flag.
     *
     * <p>This method first checks the flag's definition in the packaged aconfig.pb in test
     * resources. If the flag is not found, return false. Otherwise:
     *
     * <ul>
     *   <li>If the flag is read-only, the static value from aconfig.pb is returned.
     *   <li>If the flag is read-write, the value is fetched using the public aconfig API to ensure
     *       the most up-to-date state.
     * </ul>
     *
     * @param flag The {@link Flag} to get.
     * @return The boolean flag value.
     */
    public static boolean getBoolean(Flag flag) throws FlagReadException {
        if (!isStaticAconfigPbEnabled()) {
            throw new FlagReadException(
                    flag.fullFlagName(), "Static aconfig.pb is not enabled or failed to load.");
        }

        if (!Loader.ACONFIG_PB_FLAGS.containsKey(flag.fullFlagName())) {
            return false;
        }
        Aconfig.parsed_flag staticFlag = Loader.ACONFIG_PB_FLAGS.get(flag.fullFlagName());
        // If the flag is READ_ONLY, read the flag value from the aconfig.pb in test resources
        if (staticFlag.getPermission().equals(Aconfig.flag_permission.READ_ONLY)) {
            Log.d(
                    TAG,
                    String.format(
                            "Read flag value from test resources: %s - %s | %s",
                            flag.fullFlagName(),
                            staticFlag.getPermission(),
                            staticFlag.getState()));
            return staticFlag.getState().equals(Aconfig.flag_state.ENABLED);
        }
        // If the flag is READ_WRITE, read the flag value through public API
        return getFlagBooleanViaPublicApi(flag);
    }

    private static boolean getFlagBooleanViaPublicApi(Flag flag) {
        if (!SdkLevel.isAtLeastB()) {
            return false;
        }

        AconfigPackage aconfigPackage =
                ACONFIG_PACKAGE.computeIfAbsent(
                        flag.packageName(),
                        p -> {
                            try {
                                return AconfigPackage.load(p);
                            } catch (AconfigStorageReadException e) {
                                Log.w(TAG, e);
                                return null;
                            }
                        });
        // If the flag package or the flag is missing, consider the flag as false
        // The test to test the flag off behavior should be executed
        if (aconfigPackage != null) {
            boolean value =
                    aconfigPackage.getBooleanFlagValue(flag.simpleFlagName(), /* default= */ false);
            Log.d(
                    TAG,
                    String.format(
                            "Read flag value from public API: %s: %s", flag.fullFlagName(), value));
            return value;
        }
        Log.d(
                TAG,
                String.format(
                        "Unable to find %s on device, treating as false", flag.fullFlagName()));
        return false;
    }
}
