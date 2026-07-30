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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.annotations.RequiresFlagsEnabled;
import android.platform.test.flag.junit.FlagsParameterization;
import android.platform.test.flag.junit.SetFlagsRule;

import org.junit.AssumptionViolatedException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.Description;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.junit.runners.model.Statement;

import java.util.Map;

/**
 * Unit tests for {@link SetFlagsRule} with optimized production codegen (static fields in
 * FeatureFlagsImpl).
 */
@RunWith(JUnit4.class)
public final class SetFlagsRuleOptimizedTest {

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Test
    public void overrideRwFlag_success() {
        assertFalse(Flags.flagNameRw());

        mSetFlagsRule.enableFlags(Flags.FLAG_FLAG_NAME_RW);
        assertTrue(Flags.flagNameRw());

        mSetFlagsRule.disableFlags(Flags.FLAG_FLAG_NAME_RW);
        assertFalse(Flags.flagNameRw());
    }

    @Test
    public void flagsResetAfterTest_initialState() {
        assertFalse(Flags.flagNameRw());
    }

    @Test
    @EnableFlags(Flags.FLAG_FLAG_NAME_RW)
    public void enableFlagsAnnotation_rwFlagEnabled() {
        assertTrue(Flags.flagNameRw());
    }

    @Test
    @DisableFlags(Flags.FLAG_FLAG_NAME_RW)
    public void disableFlagsAnnotation_rwFlagDisabled() {
        assertFalse(Flags.flagNameRw());
    }

    @Test
    public void overrideRoFlag_sameValuePasses() {
        // Default for flagNameRo is true
        mSetFlagsRule.enableFlags(Flags.FLAG_FLAG_NAME_RO);
        assertTrue(Flags.flagNameRo());
    }

    @Test
    public void overrideRoFlag_differentValueSkips() {
        // Setting final RO flag to false (differs from default true) should skip test via
        // assumeFalse
        assertThrows(
                AssumptionViolatedException.class,
                () -> {
                    mSetFlagsRule.disableFlags(Flags.FLAG_FLAG_NAME_RO);
                });
    }

    @Test
    public void flagsParameterization_rwFlag() throws Throwable {
        FlagsParameterization parameterization =
                new FlagsParameterization(Map.of(Flags.FLAG_FLAG_NAME_RW, true));
        SetFlagsRule rule = new SetFlagsRule(parameterization);
        rule.apply(
                        new Statement() {
                            @Override
                            public void evaluate() {
                                assertTrue(Flags.flagNameRw());
                            }
                        },
                        Description.EMPTY)
                .evaluate();
        assertFalse(Flags.flagNameRw());
    }

    @Test
    public void disableFlagsAnnotation_roFlag_differentValueSkips() {
        @DisableFlags(Flags.FLAG_FLAG_NAME_RO)
        class TestClass {}

        SetFlagsRule rule = new SetFlagsRule();
        assertThrows(
                AssumptionViolatedException.class,
                () -> {
                    rule.apply(
                                    new Statement() {
                                        @Override
                                        public void evaluate() {}
                                    },
                                    Description.createTestDescription(
                                            TestClass.class, "testMethod"))
                            .evaluate();
                });
    }

    @Test
    public void requiresFlagsEnabled_rwFlag_matchesValue() throws Throwable {
        @RequiresFlagsEnabled(Flags.FLAG_FLAG_NAME_RW)
        class TestClass {}

        // Set flagNameRw to true before evaluating
        mSetFlagsRule.enableFlags(Flags.FLAG_FLAG_NAME_RW);

        SetFlagsRule rule = new SetFlagsRule();
        rule.apply(
                        new Statement() {
                            @Override
                            public void evaluate() {
                                assertTrue(Flags.flagNameRw());
                            }
                        },
                        Description.createTestDescription(TestClass.class, "testMethod"))
                .evaluate();
    }

    @Test
    public void flagsParameterization_roFlag_differentValueSkips() {
        FlagsParameterization parameterization =
                new FlagsParameterization(Map.of(Flags.FLAG_FLAG_NAME_RO, false));
        SetFlagsRule rule = new SetFlagsRule(parameterization);
        assertThrows(
                AssumptionViolatedException.class,
                () -> {
                    rule.apply(
                                    new Statement() {
                                        @Override
                                        public void evaluate() {}
                                    },
                                    Description.EMPTY)
                            .evaluate();
                });
    }

    @Test
    public void flagsResetAfterExceptionInTest() {
        SetFlagsRule rule = new SetFlagsRule();
        assertThrows(
                RuntimeException.class,
                () -> {
                    rule.apply(
                                    new Statement() {
                                        @Override
                                        public void evaluate() {
                                            rule.enableFlags(Flags.FLAG_FLAG_NAME_RW);
                                            assertTrue(Flags.flagNameRw());
                                            throw new RuntimeException("test failure");
                                        }
                                    },
                                    Description.EMPTY)
                            .evaluate();
                });
        assertFalse(Flags.flagNameRw());
    }
}
