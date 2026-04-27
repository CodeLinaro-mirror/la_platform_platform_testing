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
package android.platform.test.microbenchmark;

import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Instrumentation;
import android.content.Context;
import android.os.BatteryManager;
import android.os.Bundle;

import androidx.test.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.rules.TestRule;
import org.junit.runner.Description;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.junit.runners.model.Statement;
import org.mockito.ArgumentCaptor;

import java.util.List;

@RunWith(JUnit4.class)
public class MetricTrackingRuleTest {

    private Instrumentation mOriginalInstrumentation;
    private Bundle mOriginalArguments;
    private Instrumentation mMockInstrumentation;

    @Before
    public void setUp() {
        mOriginalInstrumentation = InstrumentationRegistry.getInstrumentation();
        mOriginalArguments = InstrumentationRegistry.getArguments();

        mMockInstrumentation = mock(Instrumentation.class);
        Context mockContext = mock(Context.class);
        BatteryManager mockBatteryManager = mock(BatteryManager.class);
        when(mockContext.getSystemService(Context.BATTERY_SERVICE)).thenReturn(mockBatteryManager);
        when(mMockInstrumentation.getContext()).thenReturn(mockContext);

        InstrumentationRegistry.registerInstance(mMockInstrumentation, mOriginalArguments);
    }

    @After
    public void tearDown() {
        InstrumentationRegistry.registerInstance(mOriginalInstrumentation, mOriginalArguments);
    }

    @Test
    public void testTracksClassRuleDuration() throws Throwable {
        TestRule mockRule = new DummyTestRule();
        MetricTrackingRule trackingRule = new MetricTrackingRule(mockRule, "atClassRule");

        Statement stubStatement =
                new Statement() {
                    @Override
                    public void evaluate() throws Throwable {
                        // Do nothing
                    }
                };

        trackingRule.apply(stubStatement, Description.EMPTY).evaluate();

        ArgumentCaptor<Bundle> bundleCaptor = ArgumentCaptor.forClass(Bundle.class);
        verify(mMockInstrumentation, atLeastOnce()).sendStatus(eq(2), bundleCaptor.capture());

        List<Bundle> capturedBundles = bundleCaptor.getAllValues();
        boolean foundClassRuleDuration = false;

        for (Bundle b : capturedBundles) {
            String key = "cb_health_atClassRule_DummyTestRule_duration_ms";
            if (b.containsKey(key)) {
                foundClassRuleDuration = true;
                long duration = b.getLong(key, -1);
                assertTrue("Duration should be >= 0", duration >= 0);
            }
        }

        assertTrue("Expected class rule duration metric", foundClassRuleDuration);
    }

    @Test
    public void testTracksRuleDuration() throws Throwable {
        TestRule mockRule = new DummyTestRule();
        MetricTrackingRule trackingRule = new MetricTrackingRule(mockRule, "atRule");

        Statement stubStatement =
                new Statement() {
                    @Override
                    public void evaluate() throws Throwable {
                        // Do nothing
                    }
                };

        trackingRule.apply(stubStatement, Description.EMPTY).evaluate();

        ArgumentCaptor<Bundle> bundleCaptor = ArgumentCaptor.forClass(Bundle.class);
        verify(mMockInstrumentation, atLeastOnce()).sendStatus(eq(2), bundleCaptor.capture());

        List<Bundle> capturedBundles = bundleCaptor.getAllValues();
        boolean foundRuleDuration = false;

        for (Bundle b : capturedBundles) {
            String key = "cb_health_atRule_DummyTestRule_duration_ms";
            if (b.containsKey(key)) {
                foundRuleDuration = true;
                long duration = b.getLong(key, -1);
                assertTrue("Duration should be >= 0", duration >= 0);
            }
        }

        assertTrue("Expected rule duration metric", foundRuleDuration);
    }

    private static class DummyTestRule implements TestRule {
        @Override
        public Statement apply(Statement base, Description description) {
            return new Statement() {
                @Override
                public void evaluate() throws Throwable {
                    base.evaluate();
                }
            };
        }
    }
}
