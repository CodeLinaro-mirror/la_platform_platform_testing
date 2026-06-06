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

package android.platform.uiautomatoraccessibility

import android.platform.test.microbenchmark.Microbenchmark
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class PlatformUiAutomatorAccessibilityTestRuleTest {

    @Test
    fun defaultConstructor_setsExpectedValues() {
        val rule = PlatformUiAutomatorAccessibilityTestRule()

        assertThat(rule.checkOnPaused).isTrue()
        assertThat(rule.runA11yCheckAfterTest).isTrue()
        assertThat(rule.deferCheckExceptions).isFalse()
    }

    @Test
    fun constructor_overridesDefaultValues() {
        val rule = PlatformUiAutomatorAccessibilityTestRule(
            checkOnPaused = false,
            runA11yCheckAfterTest = false,
            deferCheckExceptions = true
        )

        assertThat(rule.checkOnPaused).isFalse()
        assertThat(rule.runA11yCheckAfterTest).isFalse()
        assertThat(rule.deferCheckExceptions).isTrue()
    }

    @Test
    fun nonPerformanceTest_isCheckingEnabled() {
        val rule = PlatformUiAutomatorAccessibilityTestRule()
        val description = Description.createTestDescription(
            PlatformUiAutomatorAccessibilityTestRuleTest::class.java,
            "nonPerformanceTest_isCheckingEnabled"
        )

        rule.apply(emptyStatement(), description)

        assertThat(rule.isCheckingEnabled).isTrue()
    }

    @Test
    fun performanceTest_isCheckingDisabled() {
        val rule = PlatformUiAutomatorAccessibilityTestRule()
        val description = Description.createTestDescription(
            DummyPerformanceTest::class.java,
            "dummyTest"
        )

        rule.apply(emptyStatement(), description)

        assertThat(rule.isCheckingEnabled).isFalse()
    }

    private fun emptyStatement() = object : Statement() {
        override fun evaluate() {}
    }

    @RunWith(Microbenchmark::class)
    private class DummyPerformanceTest {
        @Test
        fun dummyTest() {}
    }
}
