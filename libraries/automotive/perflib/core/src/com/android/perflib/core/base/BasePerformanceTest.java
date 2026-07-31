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

import com.android.perflib.core.metrics.Kpi;
import com.android.perflib.core.metrics.Metric;
import com.android.perflib.core.metrics.MetricConfig;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.IConfigurationReceiver;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.result.ByteArrayInputStreamSource;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.InputStreamSource;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.result.proto.TestRecordProto.FailureStatus;
import com.android.tradefed.testtype.IDeviceTest;
import com.android.tradefed.testtype.IRemoteTest;
import com.android.tradefed.testtype.ITestFilterReceiver;
import com.android.tradefed.testtype.ITestInformationReceiver;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Base class for performance tests.
 *
 * <p>It provides a standard execution flow with concrete steps that could be overridden by any
 * subclass implementation to accommodate for changing flows.
 */
public abstract class BasePerformanceTest
        implements IRemoteTest, IDeviceTest, IConfigurationReceiver, ITestFilterReceiver {

    private IConfiguration mConfig;
    private ITestDevice mDevice;
    private List<Metric> mMetrics;

    @Option(name = "iterations", description = "Number of iterations to run.")
    private int mIterations = 1;

    @Option(
            name = "test-method-name",
            description = "The test method name to report in Tradefed test lifecycle events.")
    private String mTestMethodName = "performanceTest";

    @Override
    public void run(TestInformation testInfo, ITestInvocationListener listener)
            throws DeviceNotAvailableException {
        applyTestConfigOverrides();
        List<?> configMetrics = mConfig.getConfigurationObjectList("metric");
        if (configMetrics == null || configMetrics.isEmpty()) {
            listener.testRunFailed(
                    FailureDescription.create(
                            "No metrics configured.", FailureStatus.INFRA_FAILURE));
            return;
        }
        mMetrics = (List<Metric>) configMetrics;

        try {
            setUp();

            ITestDevice device = getDevice();
            for (Metric metric : mMetrics) {
                IBuildInfo buildInfo = testInfo.getBuildInfo().clone();
                metric.init(device, new MetricConfig(buildInfo));
            }

            long startTime = System.currentTimeMillis();
            TestDescription testId = new TestDescription(getClass().getName(), mTestMethodName);
            try {
                // For now we only allow 1 test per run. This limitation comes from Tradefed
                // not allowing <test> tags to have nested <object> tags, which means that our
                // configuration files are limited to have 1 <test> tag because matching metrics
                // to tests would become underspecified.
                listener.testRunStarted(getClass().getSimpleName(), /* testCount= */ 1);
                listener.testStarted(testId);

                for (int i = 0; i < mIterations; i++) {
                    runIteration(i);
                }

                for (Metric metric : mMetrics) {
                    Kpi kpi = metric.assertThreshold();
                    if (kpi.succeeded()) {
                        logKpiSummary(listener, kpi);
                    } else {
                        listener.testRunFailed(kpi.getFailure());
                    }
                    logRawMetricData(listener, metric);
                }
            } finally {
                listener.testEnded(testId, new HashMap<String, String>());
                long elapsedTime = System.currentTimeMillis() - startTime;
                // We are not processing runMetrics for now.
                listener.testRunEnded(elapsedTime, /* runMetrics= */ new HashMap<String, String>());
            }
        } finally {
            cleanUp();
        }
    }

    /**
     * Set up the test environment before the test run starts.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void setUp() throws DeviceNotAvailableException {}

    /**
     * Run a single iteration of the performance test.
     *
     * @param iteration The index of the current iteration.
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void runIteration(int iteration) throws DeviceNotAvailableException {
        setUpIteration();
        for (Metric metric : mMetrics) {
            metric.startSession();
        }
        triggerCuj();
        for (Metric metric : mMetrics) {
            metric.stopSession();
        }
    }

    /**
     * Set up the test environment before each iteration.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void setUpIteration() throws DeviceNotAvailableException {}

    /**
     * Trigger the Critical User Journey (CUJ) for the performance test.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public abstract void triggerCuj() throws DeviceNotAvailableException;

    /**
     * Clean up the test environment after the test run finishes.
     *
     * @throws DeviceNotAvailableException if the device is not available.
     */
    public void cleanUp() throws DeviceNotAvailableException {}

    protected void logKpiSummary(ITestInvocationListener listener, Kpi kpi) {
        try (ByteArrayInputStreamSource source =
                new ByteArrayInputStreamSource(kpi.getSummary().getBytes())) {
            listener.testLog(kpi.getMetricName() + "_summary", LogDataType.TEXT, source);
        }
    }

    protected void logRawMetricData(ITestInvocationListener listener, Metric metric) {
        for (Metric.LogData logData : metric.getRawLogData()) {
            try (InputStreamSource source = logData.getResults()) {
                listener.testLog(logData.getMetricName(), logData.getDataType(), source);
            }
        }
    }

    private void applyTestConfigOverrides() {
        List<?> configs = mConfig.getConfigurationObjectList("config");
        if (configs == null) {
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
            OptionSetter setter = new OptionSetter(this);
            List<Field> fields = OptionSetter.getOptionFieldsForClass(this.getClass());
            Map<String, Field> optionFields = new HashMap<>();
            Set<String> validOptionNames = new HashSet<>();
            for (Field field : fields) {
                Option option = field.getAnnotation(Option.class);
                validOptionNames.add(option.name());
                optionFields.put(option.name(), field);
            }

            for (TestConfig testConfig : testConfigs) {
                for (String optionName : validOptionNames) {
                    List<String> values = testConfig.getOption(optionName);
                    if (values != null && !values.isEmpty()) {
                        Field field = optionFields.get(optionName);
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

    @Override
    public void setConfiguration(IConfiguration configuration) {
        mConfig = configuration;
    }

    @Override
    public void setDevice(ITestDevice device) {
        mDevice = device;
    }

    @Override
    public ITestDevice getDevice() {
        return mDevice;
    }

    @Override
    public void addIncludeFilter(String filter) {}

    @Override
    public void addExcludeFilter(String filter) {}

    @Override
    public void addAllIncludeFilters(Set<String> filters) {}

    @Override
    public void addAllExcludeFilters(Set<String> filters) {}

    @Override
    public void clearIncludeFilters() {}

    @Override
    public void clearExcludeFilters() {}

    @Override
    public Set<String> getIncludeFilters() {
        return Collections.emptySet();
    }

    @Override
    public Set<String> getExcludeFilters() {
        return Collections.emptySet();
    }
}
