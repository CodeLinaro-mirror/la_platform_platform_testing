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

import android.os.Bundle;
import android.os.SystemClock;

import org.junit.rules.TestRule;
import org.junit.runner.Description;
import org.junit.runners.model.Statement;

/**
 * A {@link TestRule} that wraps another {@code TestRule} to track the duration of its execution. It
 * measures the time spent within the wrapped rule's {@code apply} and {@code evaluate} methods,
 * subtracting the inner statement's execution time to isolate the rule's own duration, and reports
 * it as a metric via the {@link androidx.test.InstrumentationRegistry}.
 *
 * <p>This is primarily used by the {@link Microbenchmark} runner to record execution times for
 * {@code @Rule} and {@code @ClassRule} annotations.
 */
class MetricTrackingRule implements TestRule {

    private final TestRule mRule;
    private final String mRuleType;

    /**
     * Constructs a new metric tracking rule.
     *
     * @param rule The original {@link TestRule} to be wrapped and measured.
     * @param ruleType The string identifier for the rule type (e.g. "atClassRule", "atRule",
     *     "atTightRule").
     */
    MetricTrackingRule(TestRule rule, String ruleType) {
        mRule = rule;
        mRuleType = ruleType;
    }

    @Override
    public Statement apply(Statement base, Description description) {
        return new Statement() {
            @Override
            public void evaluate() throws Throwable {
                // Rules are nested, so we capture the total time spent executing the rule and
                // then subtract all of the time spent executing the rules nested inside of the
                // rule. This yields the total time spent executing just this rule's code.
                long start = SystemClock.uptimeMillis();
                long[] innerDuration = new long[1];
                Statement trackingBase =
                        new Statement() {
                            @Override
                            public void evaluate() throws Throwable {
                                long innerStart = SystemClock.uptimeMillis();
                                try {
                                    base.evaluate();
                                } finally {
                                    innerDuration[0] = SystemClock.uptimeMillis() - innerStart;
                                }
                            }
                        };
                try {
                    mRule.apply(trackingBase, description).evaluate();
                } finally {
                    long totalDuration = SystemClock.uptimeMillis() - start;
                    long ruleDuration = totalDuration - innerDuration[0];

                    Bundle results = new Bundle();
                    String key =
                            String.format(
                                    "cb_health_%s_%s_duration_ms",
                                    mRuleType, mRule.getClass().getSimpleName());
                    results.putLong(key, ruleDuration);
                    androidx.test.InstrumentationRegistry.getInstrumentation()
                            .sendStatus(2, results);
                }
            }
        };
    }
}
