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

import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.util.MultiMap;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Configuration object to programmatically override options in the performance test. */
public class TestConfig {

    @Option(name = "option", description = "Option overrides for the test.")
    protected MultiMap<String, String> mOptions = new MultiMap<>();

    /** Returns the list of values of the option override for the given key, or null if not set. */
    public List<String> getOption(String key) {
        return mOptions.get(key);
    }

    /**
     * Applies option overrides defined in {@link TestConfig} objects within the configuration to
     * the given test.
     *
     * @param test the performance test to apply overrides to.
     * @param config the configuration containing the {@link TestConfig} objects.
     * @throws RuntimeException if overrides fail to apply.
     */
    public static void applyOverrides(BasePerformanceTest test, IConfiguration config) {
        List<?> configs = config.getConfigurationObjectList("config");
        if (configs == null || configs.isEmpty()) {
            return;
        }
        List<TestConfig> testConfigs = new ArrayList<>();
        for (Object configObj : configs) {
            if (configObj instanceof TestConfig) {
                testConfigs.add((TestConfig) configObj);
            }
        }
        if (testConfigs.isEmpty()) {
            return;
        }
        try {
            OptionSetter setter = new OptionSetter(test);
            List<Field> fields = OptionSetter.getOptionFieldsForClass(test.getClass());
            Map<String, Field> optionFields = new HashMap<>();
            for (Field field : fields) {
                Option option = field.getAnnotation(Option.class);
                optionFields.put(option.name(), field);
            }

            for (TestConfig testConfig : testConfigs) {
                for (Map.Entry<String, Field> option : optionFields.entrySet()) {
                    String optionName = option.getKey();
                    Field field = option.getValue();
                    List<String> values = testConfig.getOption(optionName);
                    if (values != null && !values.isEmpty()) {
                        if (Map.class.isAssignableFrom(field.getType())) {
                            for (String value : values) {
                                int eqIdx = value.indexOf('=');
                                if (eqIdx <= 0) {
                                    throw new RuntimeException(
                                            "Invalid map option format: " + value);
                                }
                                String mapKey = value.substring(0, eqIdx).trim();
                                String mapValue = value.substring(eqIdx + 1).trim();
                                setter.setOptionValue(optionName, mapKey, mapValue);
                            }
                        } else {
                            for (String value : values) {
                                setter.setOptionValue(optionName, value);
                            }
                        }
                    }
                }
            }
        } catch (ConfigurationException e) {
            throw new RuntimeException("Failed to apply TestConfig overrides", e);
        }
    }
}
