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
package com.android.perflib.core.tests;

import com.android.perflib.core.base.BasePerformanceTest;
import com.android.perflib.core.base.TestConfig;
import com.android.perflib.core.metrics.Kpi;
import com.android.perflib.core.metrics.Metric;
import com.android.perflib.core.metrics.MetricConfig;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.util.MultiMap;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TestConfigTest {

    private ITestInvocationListener mListener;
    private IConfiguration mConfig;
    private TestInformation mTestInfo;
    private ITestDevice mDevice;
    private List<Metric> mMetrics;
    private Metric mMockMetric;
    private IBuildInfo mBuildInfo;

    @Before
    public void setUp() {
        mListener = Mockito.mock(ITestInvocationListener.class);
        mConfig = Mockito.mock(IConfiguration.class);
        mTestInfo = Mockito.mock(TestInformation.class);
        mDevice = Mockito.mock(ITestDevice.class);
        mBuildInfo = Mockito.mock(IBuildInfo.class);
        mMetrics = new ArrayList<>();

        Mockito.doReturn(mBuildInfo).when(mTestInfo).getBuildInfo();
        Mockito.doReturn(mBuildInfo).when(mBuildInfo).clone();

        mMockMetric = Mockito.mock(Metric.class);
        mMetrics.add(mMockMetric);

        Kpi kpi = new Kpi("MockMetric", "mock_summary", null);
        Mockito.doReturn(kpi).when(mMockMetric).assertThreshold();
        Mockito.doReturn(Collections.emptyList()).when(mMockMetric).getRawLogData();

        Mockito.doReturn(mMetrics).when(mConfig).getConfigurationObjectList("metric");
    }

    @Test
    public void testTestConfigOverrides() throws Exception {
        TestConfig testConfig = new TestConfig();
        OptionSetter configSetter = new OptionSetter(testConfig);
        configSetter.setOptionValue("option", "iterations", "3");
        configSetter.setOptionValue("option", "subclass-option", "overridden");
        configSetter.setOptionValue("option", "boolean-option", "true");
        configSetter.setOptionValue("option", "long-option", "123456789");
        configSetter.setOptionValue("option", "double-option", "3.14159");
        configSetter.setOptionValue("option", "non-existent-option", "ignored-value");
        configSetter.setOptionValue("option", "list-option", "list-val1");
        configSetter.setOptionValue("option", "list-option", "list-val2");
        configSetter.setOptionValue("option", "map-option", "key1 = val1");
        configSetter.setOptionValue("option", "map-option", "key2=val2");

        Mockito.doReturn(Collections.singletonList(testConfig))
                .when(mConfig)
                .getConfigurationObjectList("config");

        TestConfigPerfTest test = new TestConfigPerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        // Verify iterations override worked
        Mockito.verify(mMockMetric, Mockito.times(1))
                .init(Mockito.any(ITestDevice.class), Mockito.any(MetricConfig.class));
        Mockito.verify(mMockMetric, Mockito.times(3)).startSession();
        Mockito.verify(mMockMetric, Mockito.times(3)).stopSession();

        // Verify subclass option override worked
        Assert.assertEquals("overridden", test.getSubclassOption());
        Assert.assertEquals(true, test.getBooleanOption());
        Assert.assertEquals(123456789L, test.getLongOption());
        Assert.assertEquals(3.14159, test.getDoubleOption(), 0.00001);

        Assert.assertEquals(2, test.getListOption().size());
        Assert.assertEquals("list-val1", test.getListOption().get(0));
        Assert.assertEquals("list-val2", test.getListOption().get(1));

        Assert.assertEquals(2, test.getMapOption().size());
        Assert.assertEquals("val1", test.getMapOption().get("key1")); // trimmed
        Assert.assertEquals("val2", test.getMapOption().get("key2"));
    }

    @Test
    public void testTestConfigOverrides_wrongType() throws Exception {
        TestConfig testConfig = new TestConfig();
        OptionSetter configSetter = new OptionSetter(testConfig);
        configSetter.setOptionValue("option", "iterations", "not-a-number");

        Mockito.doReturn(Collections.singletonList(testConfig))
                .when(mConfig)
                .getConfigurationObjectList("config");

        TestConfigPerfTest test = new TestConfigPerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        try {
            test.run(mTestInfo, mListener);
            Assert.fail("Expected RuntimeException was not thrown");
        } catch (RuntimeException e) {
            Assert.assertEquals("Failed to apply TestConfig overrides", e.getMessage());
            Assert.assertTrue(e.getCause() instanceof ConfigurationException);
            Assert.assertTrue(e.getCause().getMessage().contains("iterations"));
        }
    }

    @Test
    public void testTestConfigOverrides_multipleConfigs() throws Exception {
        TestConfig testConfig1 = new TestConfig();
        OptionSetter configSetter1 = new OptionSetter(testConfig1);
        configSetter1.setOptionValue("option", "iterations", "2");
        configSetter1.setOptionValue("option", "subclass-option", "first");

        TestConfig testConfig2 = new TestConfig();
        OptionSetter configSetter2 = new OptionSetter(testConfig2);
        configSetter2.setOptionValue("option", "iterations", "4");
        configSetter2.setOptionValue("option", "subclass-option", "second");

        List<TestConfig> configs = new ArrayList<>();
        configs.add(testConfig1);
        configs.add(testConfig2);

        Mockito.doReturn(configs).when(mConfig).getConfigurationObjectList("config");

        TestConfigPerfTest test = new TestConfigPerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Mockito.verify(mMockMetric, Mockito.times(1))
                .init(Mockito.any(ITestDevice.class), Mockito.any(MetricConfig.class));
        Mockito.verify(mMockMetric, Mockito.times(4)).startSession();
        Mockito.verify(mMockMetric, Mockito.times(4)).stopSession();

        Assert.assertEquals("second", test.getSubclassOption());
    }

    @Test
    public void testTestConfigOverrides_invalidMapFormat() throws Exception {
        TestConfig testConfig = new TestConfig();
        OptionSetter configSetter = new OptionSetter(testConfig);
        configSetter.setOptionValue("option", "map-option", "invalid-format");

        Mockito.doReturn(Collections.singletonList(testConfig))
                .when(mConfig)
                .getConfigurationObjectList("config");

        TestConfigPerfTest test = new TestConfigPerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        try {
            test.run(mTestInfo, mListener);
            Assert.fail("Expected RuntimeException was not thrown");
        } catch (RuntimeException e) {
            Assert.assertTrue(e.getMessage().contains("Invalid map option format"));
        }
    }

    @Test
    public void testTestConfigOverrides_programmaticOverride() throws Exception {
        ProgrammaticTestConfig testConfig = new ProgrammaticTestConfig();

        Mockito.doReturn(Collections.singletonList(testConfig))
                .when(mConfig)
                .getConfigurationObjectList("config");

        TestConfigPerfTest test = new TestConfigPerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Mockito.verify(mMockMetric, Mockito.times(3)).startSession();

        Assert.assertEquals("programmatic-override", test.getSubclassOption());
    }

    @Test
    public void testTestConfigOverrides_withNonTestConfigObjects() throws Exception {
        TestConfig testConfig = new TestConfig();
        OptionSetter configSetter = new OptionSetter(testConfig);
        configSetter.setOptionValue("option", "iterations", "3");

        // Prepare a list containing TestConfig AND some other object (e.g. String)
        List<Object> configs = new ArrayList<>();
        configs.add("not-a-test-config-object"); // This should be filtered out
        configs.add(testConfig);

        Mockito.doReturn(configs).when(mConfig).getConfigurationObjectList("config");

        TestConfigPerfTest test = new TestConfigPerfTest();
        test.setConfiguration(mConfig);
        test.setDevice(mDevice);

        test.run(mTestInfo, mListener);

        Mockito.verify(mMockMetric, Mockito.times(3)).startSession();
    }

    public static class TestConfigPerfTest extends BasePerformanceTest {
        @Option(name = "subclass-option", description = "Option in subclass.")
        private String mSubclassOption = "default";

        @Option(name = "boolean-option", description = "Boolean option.")
        private boolean mBooleanOption = false;

        @Option(name = "long-option", description = "Long option.")
        private long mLongOption = 0L;

        @Option(name = "double-option", description = "Double option.")
        private double mDoubleOption = 0.0;

        @Option(name = "list-option", description = "List option.")
        private List<String> mListOption = new ArrayList<>();

        @Option(name = "map-option", description = "Map option.")
        private Map<String, String> mMapOption = new HashMap<>();

        public String getSubclassOption() {
            return mSubclassOption;
        }

        public boolean getBooleanOption() {
            return mBooleanOption;
        }

        public long getLongOption() {
            return mLongOption;
        }

        public double getDoubleOption() {
            return mDoubleOption;
        }

        public List<String> getListOption() {
            return mListOption;
        }

        public Map<String, String> getMapOption() {
            return mMapOption;
        }

        @Override
        public void triggerCuj() throws DeviceNotAvailableException {}
    }

    private static class ProgrammaticTestConfig extends TestConfig {
        private boolean mIsInit = false;

        @Override
        public List<String> getOption(String key) {
            if (!mIsInit) {
                mOptions = new MultiMap<>();
                mOptions.put("iterations", "3");
                mOptions.put("subclass-option", "programmatic-override");
                mIsInit = true;
            }
            return mOptions.get(key);
        }
    }
}
