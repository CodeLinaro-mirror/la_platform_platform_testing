/*
 * Copyright (C) 2024 The Android Open Source Project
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

package android.tools.flicker.junit

import android.annotation.SuppressLint
import android.app.Instrumentation
import android.os.Bundle
import android.platform.test.annotations.RequiresFlagsDisabled
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.CheckFlagsRule
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import android.platform.test.flag.junit.IFlagsValueProvider
import android.platform.test.flag.util.FlagReadException
import android.tools.Scenario
import android.tools.Timestamps
import android.tools.device.apphelpers.BrowserAppHelper
import android.tools.flicker.AssertionInvocationGroup
import android.tools.flicker.FlickerBuilder
import android.tools.flicker.FlickerConfig
import android.tools.flicker.FlickerTest
import android.tools.flicker.FlickerTestFactory
import android.tools.flicker.IS_FAAS_ENABLED
import android.tools.flicker.ScenarioInstance
import android.tools.flicker.annotation.FlickerConfigProvider
import android.tools.flicker.annotation.FlickerServiceCompatible
import android.tools.flicker.assertions.FlickerChecker
import android.tools.flicker.assertors.AssertionTemplate
import android.tools.flicker.config.FlickerConfig
import android.tools.flicker.config.FlickerConfigEntry
import android.tools.flicker.config.ScenarioId
import android.tools.flicker.extractors.ScenarioExtractor
import android.tools.flicker.extractors.TraceSlice
import android.tools.flicker.isShellTransitionsEnabled
import android.tools.getScenarioTraces
import android.tools.io.Reader
import android.tools.testutils.CleanFlickerEnvironmentRule
import androidx.test.filters.FlakyTest
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth
import org.junit.Assume
import org.junit.ClassRule
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runner.manipulation.Filter
import org.junit.runner.notification.RunNotifier
import org.junit.runners.MethodSorters
import org.junit.runners.Parameterized
import org.junit.runners.model.TestClass
import org.junit.runners.parameterized.TestWithParameters
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.argThat
import org.mockito.Mockito.atLeast
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify

/**
 * Contains [FlickerJUnit4ClassRunner] tests.
 *
 * To run this test: `atest FlickerLibTest:LegacyFlickerJUnit4ClassRunnerTest`
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@SuppressLint("VisibleForTests")
class FlickerJUnit4ClassRunnerTest {
    @Test
    fun doesNotRunWithEmptyTestParameter() {
        val testClass = TestClass(SimpleFaasTest::class.java)
        val test = TestWithParameters("[PARAMS]", testClass, listOf())
        try {
            val runner = createRunner(test)
            runner.run(RunNotifier())
            error("Expected runner to fail but did not")
        } catch (e: Throwable) {
            Truth.assertWithMessage("Expected failure")
                .that(e)
                .hasMessageThat()
                .contains(NO_SCENARIO_MESSAGE)
        }
    }

    @Test
    fun doesNotRunWithoutValidFlickerTest() {
        val testClass = TestClass(SimpleFaasTest::class.java)
        val test = TestWithParameters("[PARAMS]", testClass, listOf("invalid param"))
        try {
            val runner = createRunner(test)
            runner.run(RunNotifier())
            error("Expected runner to fail but did not")
        } catch (e: Throwable) {
            Truth.assertWithMessage("Expected failure")
                .that(e)
                .hasMessageThat()
                .contains(NO_SCENARIO_MESSAGE)
        }
    }

    @Test
    fun runsWithValidFlickerTest() {
        val testClass = TestClass(SimpleFaasTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = createRunner(test)
        runner.run(RunNotifier())
    }

    @Test
    fun flakyTestsRunWithNoFilter() {
        val testClass = TestClass(SimpleTestWithFlakyTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = createRunner(test)
        flakyTestRuns = 0
        runner.run(RunNotifier())
        Truth.assertThat(runner.testCount()).isEqualTo(2)
        Truth.assertThat(flakyTestRuns).isEqualTo(1)
    }

    @Test
    fun canFilterOutFlakyTests() {
        val testClass = TestClass(SimpleTestWithFlakyTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = createRunner(test)
        runner.filter(FLAKY_TEST_FILTER)
        flakyTestRuns = 0
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)
        Truth.assertThat(runner.testCount()).isEqualTo(1)
        Truth.assertThat(flakyTestRuns).isEqualTo(0)
        verify(notifier, never())
            .fireTestStarted(
                argThat { description -> description.methodName.contains("flakyTest") }
            )
    }

    @FlakyTest
    @Test
    fun injectsFlickerServiceTests() {
        Assume.assumeTrue(isShellTransitionsEnabled)
        Assume.assumeTrue(IS_FAAS_ENABLED)

        val testClass = TestClass(SimpleFaasTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = createRunner(test)
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)
        Truth.assertThat(runner.testCount()).isAtLeast(2)
        verify(notifier).fireTestStarted(argThat { it.methodName.contains("test") })
        verify(notifier).fireTestFinished(argThat { it.methodName.contains("test") })
        verify(notifier, atLeast(1)).fireTestStarted(argThat { it.methodName.contains("FaaS") })
        verify(notifier, atLeast(1)).fireTestFinished(argThat { it.methodName.contains("FaaS") })
    }

    @Test
    fun skipsNonBlockingFaasTestsIfRequested() {
        val arguments = Bundle()
        arguments.putString(Scenario.FAAS_BLOCKING, "true")
        val testClass = TestClass(SimpleFaasTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = createRunner(test, arguments)
        val notifier = mock(RunNotifier::class.java)

        runner.run(notifier)
        Truth.assertThat(runner.testCount()).isAtLeast(2)
        verify(notifier, atLeast(2)).fireTestStarted(argThat { it.methodName.contains("FaaS") })
        verify(notifier, atLeast(1))
            .fireTestAssumptionFailed(argThat { it.description.methodName.contains("FaaS") })
        verify(notifier, atLeast(2)).fireTestFinished(argThat { it.methodName.contains("FaaS") })
    }

    @Test
    fun runBlockingFaasTestsIfRequested() {
        val arguments = Bundle()
        arguments.putString(Scenario.FAAS_BLOCKING, "false")
        val testClass = TestClass(SimpleFaasTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = createRunner(test, arguments)
        val notifier = mock(RunNotifier::class.java)

        runner.run(notifier)
        Truth.assertThat(runner.testCount()).isAtLeast(2)
        verify(notifier, atLeast(2)).fireTestStarted(argThat { it.methodName.contains("FaaS") })
        verify(notifier, never())
            .fireTestAssumptionFailed(argThat { it.description.methodName.contains("FaaS") })
        verify(notifier, atLeast(2)).fireTestFinished(argThat { it.methodName.contains("FaaS") })
    }

    /*@Test
    fun injectedFlickerTestsAreNotExcludedByFilter() {
        Assume.assumeTrue(isShellTransitionsEnabled)
        Assume.assumeTrue(IS_FAAS_ENABLED)

        val testClass = TestClass(SimpleFaasTestWithFlakyTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val runner = FlickerBlockJUnit4ClassRunner(test)
        runner.filter(FLAKY_TEST_FILTER)
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)
        val executionErrors = runner.executionErrors()
        if (executionErrors.isNotEmpty()) {
            throw executionErrors.first()
        }
        Truth.assertThat(runner.testCount()).isAtLeast(2)
        verify(notifier).fireTestStarted(argThat { it.methodName.contains("test") })
        verify(notifier).fireTestFinished(argThat { it.methodName.contains("test") })
        verify(notifier, atLeast(1)).fireTestStarted(argThat { it.methodName.contains("FaaS") })
        verify(notifier, atLeast(1)).fireTestFinished(argThat { it.methodName.contains("FaaS") })
        verify(notifier, never())
            .fireTestStarted(
                argThat { description -> description.methodName.contains("flakyTest") }
            )
    }

    @Test
    fun transitionNotRerunWithFaasEnabled() {
        Assume.assumeTrue(isShellTransitionsEnabled)
        Assume.assumeTrue(IS_FAAS_ENABLED)

        transitionRunCount = 0
        val testClass = TestClass(TransitionRunCounterWithFaasTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))

        val runner = FlickerBlockJUnit4ClassRunner(test)
        runner.run(RunNotifier())
        Truth.assertThat(parameters[0].flicker.faasEnabled).isTrue()
        val executionError = parameters[0].flicker.result!!.transitionExecutionError
        Truth.assertWithMessage(
                "No flicker execution errors were expected but got some ::$executionError"
            )
            .that(executionError)
            .isNull()

        Assert.assertEquals(1, transitionRunCount)
        transitionRunCount = 0
    }*/

    @Test
    fun skipsClassWhenRequiresFlagsDisabledFails() {
        transitionRunCount = 0
        val testClass = TestClass(RequiresFlagsDisabledOnClassTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val flagsProvider = IFlagsValueProvider { flag ->
            if (flag == "flagA") true else throw FlagReadException(flag, "unknown")
        }
        customFlagsProvider = flagsProvider
        val runner = createRunner(test, flagsValueProvider = flagsProvider)
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)

        Truth.assertThat(transitionRunCount).isEqualTo(0)
        verify(notifier, atLeast(1)).fireTestAssumptionFailed(argThat { it.description.isTest })
        verify(notifier, never()).fireTestFailure(any())
    }

    @Test
    fun runsClassWhenRequiresFlagsDisabledPasses() {
        transitionRunCount = 0
        val testClass = TestClass(RequiresFlagsDisabledOnClassTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val flagsProvider = IFlagsValueProvider { flag ->
            if (flag == "flagA") false else throw FlagReadException(flag, "unknown")
        }
        customFlagsProvider = flagsProvider
        val runner = createRunner(test, flagsValueProvider = flagsProvider)
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)

        Truth.assertThat(transitionRunCount).isEqualTo(1)
        verify(notifier, never()).fireTestAssumptionFailed(any())
        verify(notifier, never()).fireTestFailure(any())
    }

    @Test
    fun skipsClassWhenRequiresFlagsEnabledFails() {
        transitionRunCount = 0
        val testClass = TestClass(RequiresFlagsEnabledOnClassTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val flagsProvider = IFlagsValueProvider { flag ->
            if (flag == "flagA") false else throw FlagReadException(flag, "unknown")
        }
        customFlagsProvider = flagsProvider
        val runner = createRunner(test, flagsValueProvider = flagsProvider)
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)

        Truth.assertThat(transitionRunCount).isEqualTo(0)
        verify(notifier, atLeast(1)).fireTestAssumptionFailed(argThat { it.description.isTest })
        verify(notifier, never()).fireTestFailure(any())
    }

    @Test
    fun skipsMethodWhenRequiresFlagsDisabledFails() {
        methodRunsCount = 0
        val testClass = TestClass(FlagAnnotatedMethodsTest::class.java)
        val parameters = FlickerTestFactory.nonRotationTests()
        val test = TestWithParameters("[PARAMS]", testClass, listOf(parameters[0]))
        val flagsProvider = IFlagsValueProvider { flag ->
            if (flag == "flagA") true else throw FlagReadException(flag, "unknown")
        }
        customFlagsProvider = flagsProvider
        val runner = createRunner(test, flagsValueProvider = flagsProvider)
        val notifier = mock(RunNotifier::class.java)
        runner.run(notifier)

        Truth.assertThat(methodRunsCount).isEqualTo(1)
        verify(notifier, atLeast(1))
            .fireTestAssumptionFailed(
                argThat { it.description.methodName.contains("testFlagsDisabled") }
            )
        verify(notifier, never())
            .fireTestAssumptionFailed(
                argThat { it.description.methodName.contains("testFlagsEnabled") }
            )
        verify(notifier, never()).fireTestFailure(any())
    }

    @Test
    fun reportsExecutionErrors() {
        checkTestRunReportsExecutionErrors(AlwaysFailExecutionTestClass::class.java)
    }

    private fun checkTestRunReportsExecutionErrors(klass: Class<*>) {
        val testClass = TestClass(klass)
        val parameters = FlickerTestFactory.nonRotationTests()
        val flickerTest = parameters.first() as FlickerTest
        val test = TestWithParameters("[PARAMS]", testClass, listOf(flickerTest))

        val runner = createRunner(test)
        val notifier = mock(RunNotifier::class.java)

        runner.run(notifier)
        verify(notifier)
            .fireTestFailure(
                argThat { failure ->
                    failure.message.contains(TRANSITION_FAILURE_MESSAGE) &&
                        failure.description.isTest &&
                        failure.description.displayName ==
                            "test[${flickerTest.scenario.description}](${klass.name})"
                }
            )
    }

    /** Below are all the mock test classes uses for testing purposes */
    @RunWith(Parameterized::class)
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    open class SimpleTest(protected val flicker: FlickerTest) {
        val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
        private val testApp: BrowserAppHelper = BrowserAppHelper(instrumentation)

        @get:Rule val checkFlagsRule = CheckFlagsRule(FLAGS_PROVIDER)

        @FlickerBuilderProvider
        open fun buildFlicker(): FlickerBuilder {
            return FlickerBuilder(instrumentation).usingExistingTraces {
                getScenarioTraces("AppLaunch")
            }
        }

        @Test
        fun test() {
            flicker.assertWm {
                // Random test to make sure flicker transition is executed
                this.visibleWindowsShownMoreThanOneConsecutiveEntry()
            }
        }
    }

    @RunWith(Parameterized::class)
    @FlickerServiceCompatible
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    open class SimpleFaasTest(flicker: FlickerTest) : SimpleTest(flicker) {
        companion object {
            @JvmStatic
            @FlickerConfigProvider
            fun flickerConfigProvider(): FlickerConfig =
                FlickerConfig()
                    .use(
                        FlickerConfigEntry(
                            scenarioId = ScenarioId("MY_CUSTOM_SCENARIO"),
                            extractor =
                                object : ScenarioExtractor {
                                    override fun extract(reader: Reader): List<TraceSlice> {
                                        return listOf(
                                            TraceSlice(Timestamps.min(), Timestamps.max())
                                        )
                                    }
                                },
                            assertions =
                                mapOf(
                                    object : AssertionTemplate("BlockingAssertion") {
                                        override fun doEvaluate(
                                            scenarioInstance: ScenarioInstance,
                                            flicker: FlickerChecker,
                                        ) {
                                            flicker.assertLayers {}
                                        }
                                    } to AssertionInvocationGroup.BLOCKING,
                                    object : AssertionTemplate("NonBlockingAssertion") {
                                        override fun doEvaluate(
                                            scenarioInstance: ScenarioInstance,
                                            flicker: FlickerChecker,
                                        ) {
                                            flicker.assertLayersEnd {}
                                        }
                                    } to AssertionInvocationGroup.NON_BLOCKING,
                                ),
                        )
                    )
        }
    }

    @RunWith(Parameterized::class)
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    class AlwaysFailExecutionTestClass(private val flicker: FlickerTest) {
        val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()

        @FlickerBuilderProvider
        fun buildFlicker(): FlickerBuilder {
            return FlickerBuilder(instrumentation).apply {
                withoutScreenRecorder()
                transitions { error(TRANSITION_FAILURE_MESSAGE) }
            }
        }

        @Test
        fun test() {
            flicker.assertWm {
                // Random test to make sure flicker transition is executed
                this.visibleWindowsShownMoreThanOneConsecutiveEntry()
            }
        }
    }

    @RunWith(Parameterized::class)
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    open class SimpleTestWithFlakyTest(flicker: FlickerTest) : SimpleTest(flicker) {
        @FlakyTest
        @Test
        fun flakyTest() {
            flakyTestRuns++
            flicker.assertWm {
                // Random test to make sure flicker transition is executed
                this.visibleWindowsShownMoreThanOneConsecutiveEntry()
            }
        }
    }

    @RunWith(Parameterized::class)
    @FlickerServiceCompatible
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    class SimpleFaasTestWithFlakyTest(flicker: FlickerTest) : SimpleTestWithFlakyTest(flicker)

    @RunWith(Parameterized::class)
    @FlickerServiceCompatible
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    class TransitionRunCounterWithFaasTest(flicker: FlickerTest) : SimpleFaasTest(flicker) {
        @FlickerBuilderProvider
        override fun buildFlicker(): FlickerBuilder {
            return FlickerBuilder(instrumentation).apply { transitions { transitionRunCount++ } }
        }
    }

    @RunWith(Parameterized::class)
    @RequiresFlagsDisabled("flagA")
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    class RequiresFlagsDisabledOnClassTest(flicker: FlickerTest) : SimpleTest(flicker) {
        @FlickerBuilderProvider
        override fun buildFlicker(): FlickerBuilder {
            return FlickerBuilder(instrumentation).apply { transitions { transitionRunCount++ } }
        }
    }

    @RunWith(Parameterized::class)
    @RequiresFlagsEnabled("flagA")
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    class RequiresFlagsEnabledOnClassTest(flicker: FlickerTest) : SimpleTest(flicker) {
        @FlickerBuilderProvider
        override fun buildFlicker(): FlickerBuilder {
            return FlickerBuilder(instrumentation).apply { transitions { transitionRunCount++ } }
        }
    }

    @RunWith(Parameterized::class)
    @Parameterized.UseParametersRunnerFactory(FlickerParametersRunnerFactory::class)
    class FlagAnnotatedMethodsTest(flicker: FlickerTest) : SimpleTest(flicker) {
        @Test
        @RequiresFlagsDisabled("flagA")
        fun testFlagsDisabled() {
            methodRunsCount++
        }

        @Test
        @RequiresFlagsEnabled("flagA")
        fun testFlagsEnabled() {
            methodRunsCount++
        }
    }

    companion object {
        const val TRANSITION_FAILURE_MESSAGE = "Transition execution failed"
        private val NO_SCENARIO_MESSAGE = "Unable to extract ${FlickerTest::class.simpleName}"

        val FLAKY_TEST_FILTER =
            object : Filter() {
                override fun shouldRun(description: Description): Boolean {
                    val hasFlakyAnnotation =
                        description.annotations.filterIsInstance<FlakyTest>().isNotEmpty()
                    if (hasFlakyAnnotation && description.isTest) {
                        return false // filter out
                    }
                    return true
                }

                override fun describe(): String {
                    return "no flaky tests"
                }
            }

        var transitionRunCount = 0
        var flakyTestRuns = 0
        var methodRunsCount = 0
        var customFlagsProvider: IFlagsValueProvider = DeviceFlagsValueProvider()
        val FLAGS_PROVIDER = IFlagsValueProvider { flag -> customFlagsProvider.getBoolean(flag) }

        private fun createRunner(
            baseTest: TestWithParameters,
            arguments: Bundle = InstrumentationRegistry.getArguments(),
            flagsValueProvider: IFlagsValueProvider = DeviceFlagsValueProvider(),
        ) =
            FlickerParametersRunnerFactory()
                .createRunnerForTestWithParameters(
                    baseTest,
                    arguments = arguments,
                    flagsValueProvider = flagsValueProvider,
                ) as FlickerJUnit4ClassRunner

        @ClassRule @JvmField val ENV_CLEANUP = CleanFlickerEnvironmentRule()
    }
}
