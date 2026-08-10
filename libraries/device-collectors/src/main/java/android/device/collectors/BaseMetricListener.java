/*
 * Copyright (C) 2017 The Android Open Source Project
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
package android.device.collectors;

import android.device.collectors.annotations.MetricOption;
import android.device.collectors.annotations.OptionClass;
import android.device.collectors.util.SendToInstrumentation;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.Trace;
import android.util.Log;

import androidx.annotation.VisibleForTesting;
import androidx.test.InstrumentationRegistry;
import androidx.test.internal.runner.listener.InstrumentationRunListener;

import org.junit.runner.Description;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.annotation.Annotation;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Base implementation of a device metric listener that will capture and output metrics for each
 * test run or test cases. Collectors will have access to {@link DataRecord} objects where they can
 * put results and the base class ensure these results will be send to the instrumentation.
 *
 * <p>Artifact storage: Unless the shell is used to write files, any subclass that uses the
 * directory created with {@link #createAndEmptyDirectory(String)} needs permission to write to
 * external storage: for tests targeting SDKs above 30 (R) that means MANAGE_EXTERNAL_STORAGE,
 * preferably granted at install time (to avoid interrupting the test). For testing at desk, run:
 *
 * <p>adb install -r -g testpackage.apk
 *
 * <p>Where "-g" grants all required permissions at install time. As MANAGE_EXTERNAL_STORAGE can be
 * difficult to grant, if your test uses the shell to write files (eg. via
 * UiDevice.executeShellCommand()), you can specify the "use-temporary-storage" option to have
 * {@link #createAndEmptyDirectory(String)} create directories on temporary storage that both the
 * ADB shell user and FilePullerLogCollector (which accesses the files via adb) can access. This
 * option can be specified in the test package's AndroidTest.xml file under the AndroidJUnitTest
 * test class options:
 *
 * <p><option name="instrumentation-arg" key="use-temporary-storage" value="true" />
 *
 * <p>Filtering: You can annotate any test method (@Test) with {@link MetricOption} and specify an
 * arbitrary group name that the test will be part of. It is possible to trigger the collection only
 * against test part of a group using '--include-filter-group [group name]' or to exclude a
 * particular group using '--exclude-filter-group [group name]'. Several group name can be passed
 * using a comma separated argument.
 */
public class BaseMetricListener extends InstrumentationRunListener {

    public static final int BUFFER_SIZE = 1024;
    // Default collect iteration interval.
    private static final int DEFAULT_COLLECT_INTERVAL = 1;

    // Default skip metric until iteration count.
    private static final int SKIP_UNTIL_DEFAULT_ITERATION = 0;

    private static final String TEMPORARY_STORAGE_PATH = "/data/local/tmp";

    /** Options keys that the collector can receive. */
    // Filter groups, comma separated list of group name to be included or excluded
    public static final String INCLUDE_FILTER_GROUP_KEY = "include-filter-group";
    public static final String EXCLUDE_FILTER_GROUP_KEY = "exclude-filter-group";
    // Argument passed to AndroidJUnitRunner to make it log-only, we shouldn't collect on log only.
    public static final String ARGUMENT_LOG_ONLY = "log";
    // Same as log, but makes it more explicit that we are disabling metric collection.
    public static final String ARGUMENT_DISABLE_METRIC_COLLECTION = "disable";
    // Collect metric every nth iteration of a test with the same name.
    public static final String COLLECT_ITERATION_INTERVAL = "collect_iteration_interval";
    /**
     * Enables an additional artifact-only iteration at the end of the test run.
     *
     * <p>During this final iteration, standard performance metric collectors are skipped to prevent
     * jank noise, while specific artifact collectors (e.g. screen recording) defined in {@link
     * #ADDITIONAL_ITERATION_COLLECTORS_OPTION} will run.
     *
     * <p>To protect the math of mean-across-iterations calculations in downstream metric utilities,
     * this final iteration uses a non-numeric suffix (e.g. {@code $additional} instead of {@code
     * $11}) when renamed. This prevents Tradefed from grouping this extra run under the main test ID.
     */
    public static final String ADDITIONAL_ARTIFACT_ITERATION_OPTION =
            "additional-artifact-iteration";

    /**
     * Specifies a comma-separated list of collector class names or aliases that should run during
     * the additional iteration.
     *
     * <p>Only the collectors explicitly listed here will execute during the final iteration enabled
     * by {@link #ADDITIONAL_ARTIFACT_ITERATION_OPTION}. All other collectors will automatically
     * skip it.
     */
    public static final String ADDITIONAL_ITERATION_COLLECTORS_OPTION =
            "additional-iteration-collectors";
    // Create output directory in temporary rather than external storage.
    public static final String ARGUMENT_USE_TEMPORARY_STORAGE = "use-temporary-storage";

    // Skip metric collection until given n iteration. Uses 1 indexing here.
    // For example if overall iteration is 10 and skip until iteration is set
    // to 3. Metric will not be collected for 1st,2nd and 3rd iteration.
    public static final String SKIP_METRIC_UNTIL_ITERATION = "skip_metric_until_iteration";

    // Number of pre-warming iterations executed before target measured iterations.
    public static final String PRE_WARMING_ITERATIONS_KEY = "pre-warming-iterations";

    private static final String NAMESPACE_SEPARATOR = ":";

    private DataRecord mRunData;
    private DataRecord mTestData;

    private Bundle mArgsBundle = null;
    private final List<String> mIncludeFilters;
    private final List<String> mExcludeFilters;
    private boolean mDisableMetricCollection = false;
    // Store the method name and invocation count.
    private Map<String, Integer> mTestIdInvocationCount = new HashMap<>();
    private int mCollectIterationInterval = 1;
    private int mSkipMetricUntilIteration = 0;
    private int mPreWarmingIterations = 0;
    private boolean mUseTemporaryStorage = false;
    private boolean mIsTestIgnored = false;

    // Whether to report the results as instrumentation results. Used by metric collector rules,
    // which do not have the information to invoke InstrumentationRunFinished() to report metrics.
    private boolean mReportAsInstrumentationResults = false;

    public BaseMetricListener() {
        mIncludeFilters = new ArrayList<>();
        mExcludeFilters = new ArrayList<>();
    }

    /**
     * Constructor to simulate receiving the instrumentation arguments. Should not be used except
     * for testing.
     */
    @VisibleForTesting
    protected BaseMetricListener(Bundle argsBundle) {
        this();
        mArgsBundle = argsBundle;
    }

    @Override
    public final void testRunStarted(Description description) throws Exception {
        long startTime = System.currentTimeMillis();
        Trace.beginSection(this.getClass().getSimpleName() + ":testRunStarted");
        setUp();
        if (!mDisableMetricCollection) {
            try {
                onTestRunStart(getRunData(), description);
            } catch (RuntimeException e) {
                // Prevent exception from reporting events.
                Log.e(getTag(), "Exception during onTestRunStart.", e);
            }
        }
        super.testRunStarted(description);
        getRunData()
                .addStringMetric(
                        String.format(
                                "cb_health_%s_testRunStarted_duration_ms",
                                this.getClass().getSimpleName()),
                        String.valueOf(System.currentTimeMillis() - startTime));
        Trace.endSection();
    }

    @Override
    public final void testRunFinished(Result result) throws Exception {
        long startTime = System.currentTimeMillis();
        Trace.beginSection(this.getClass().getSimpleName() + ":testRunFinished");
        if (!mDisableMetricCollection) {
            try {
                onTestRunEnd(getRunData(), result);
            } catch (RuntimeException e) {
                // Prevent exception from reporting events.
                Log.e(getTag(), "Exception during onTestRunEnd.", e);
            }
        }
        cleanUp();
        super.testRunFinished(result);
        getRunData()
                .addStringMetric(
                        String.format(
                                "cb_health_%s_testRunFinished_duration_ms",
                                this.getClass().getSimpleName()),
                        String.valueOf(System.currentTimeMillis() - startTime));
        Trace.endSection();
    }

    /**
     * Called when a test fails because of an unsatisfied assumption.
     * For example, when using {@code org.junit.Assume}. These tests are considered ignored,
     * so we set {@code mIsTestIgnored} to true to prevent metric collection in {@code testFinished}.
     *
     * <p>This method is invoked by the JUnit runner when an assumption failure occurs during a test.
     * An assumption failure typically means the test environment or preconditions are not met,
     * and thus the test should be skipped rather than marked as a failure.
     */
    @Override
    public void testAssumptionFailure(Failure failure) {
        mIsTestIgnored = true;
    }

    /**
     * Called when a test is ignored, typically via the {@code @Ignore} annotation.
     * We set {@code mIsTestIgnored} to true to prevent metric collection in {@code testFinished}.
     */
    @Override
    public void testIgnored(Description description) throws Exception {
        mIsTestIgnored = true;
        super.testIgnored(description);
    }

    @Override
    public final void testStarted(Description description) throws Exception {
        long startTime = System.currentTimeMillis();
        mIsTestIgnored = false;
        Trace.beginSection(this.getClass().getSimpleName() + ":testStarted");
        // Update the current invocation before proceeding with metric collection.
        // mTestIdInvocationCount uses 1 indexing.
        mTestIdInvocationCount.compute(
                description.toString(), (key, value) -> (value == null) ? 1 : value + 1);

        if (mTestData != null) {
            mTestData.clear();
        }

        if (shouldRun(description)) {
            try {
                onTestStart(getTestData(), description);
            } catch (RuntimeException e) {
                // Prevent exception from reporting events.
                Log.e(getTag(), "Exception during onTestStart.", e);
            }
            getTestData()
                    .addStringMetric(
                            String.format(
                                    "cb_health_%s_testStarted_duration_ms",
                                    this.getClass().getSimpleName()),
                            String.valueOf(System.currentTimeMillis() - startTime));
        }
        super.testStarted(description);
        Trace.endSection();
    }

    @Override
    public final void testFailure(Failure failure) throws Exception {
        long startTime = System.currentTimeMillis();
        Trace.beginSection(this.getClass().getSimpleName() + ":testFailure");
        Description description = failure.getDescription();
        if (shouldRun(description)) {
            try {
                onTestFail(getTestData(), description, failure);
            } catch (RuntimeException e) {
                // Prevent exception from reporting events.
                Log.e(getTag(), "Exception during onTestFail.", e);
            }
            getTestData()
                    .addStringMetric(
                            String.format(
                                    "cb_health_%s_testFailure_duration_ms",
                                    this.getClass().getSimpleName()),
                            String.valueOf(System.currentTimeMillis() - startTime));
        }
        super.testFailure(failure);
        Trace.endSection();
    }

    @Override
    public final void testFinished(Description description) throws Exception {
        long startTime = System.currentTimeMillis();
        Trace.beginSection(this.getClass().getSimpleName() + ":testFinished");
        if (shouldRun(description)) {
            try {
                onTestEnd(getTestData(), description);
            } catch (RuntimeException e) {
                // Prevent exception from reporting events.
                Log.e(getTag(), "Exception during onTestEnd.", e);
            }
            getTestData()
                    .addStringMetric(
                            String.format(
                                    "cb_health_%s_testFinished_duration_ms",
                                    this.getClass().getSimpleName()),
                            String.valueOf(System.currentTimeMillis() - startTime));
            // For ignored tests, we still run onTestEnd for clean up, but we do not report
            // metrics.
            if (!mIsTestIgnored && getTestData().hasMetrics()) {
                // Only send the status progress if there are metrics
                if (mReportAsInstrumentationResults) {
                    getInstrumentation().addResults(mTestData.createBundleFromMetrics());
                } else {
                    SendToInstrumentation.sendBundle(
                            getInstrumentation(), mTestData.createBundleFromMetrics());
                }
            }
        }
        super.testFinished(description);
        Trace.endSection();
    }

    @Override
    public void instrumentationRunFinished(
            PrintStream streamResult, Bundle resultBundle, Result junitResults) {
        // Test Run data goes into the INSTRUMENTATION_RESULT
        if (mRunData != null) {
            resultBundle.putAll(mRunData.createBundleFromMetrics());
        }
    }

    /**
     * Set up the metric collector.
     *
     * <p>If another class is invoking the metric collector's callbacks directly, it should call
     * this method to make sure that the metric collector is set up properly.
     */
    public final void setUp() {
        parseArguments();
        setupAdditionalArgs();
        onSetUp();
    }

    /**
     * Clean up the metric collector.
     *
     * <p>If another class is invoking the metric collector's callbacks directly, it should call
     * this method to make sure that the metric collector is cleaned up properly after collection.
     */
    public final void cleanUp() {
        onCleanUp();
    }

    /** Create a {@link DataRecord}. Exposed for testing. */
    @VisibleForTesting
    DataRecord createDataRecord() {
        return new DataRecord();
    }

    // ---------- Interfaces that can be implemented to set up and clean up metric collection.

    /** Called if custom set-up is needed for this metric collector. */
    protected void onSetUp() {
        // Does nothing by default.
    }

    protected void onCleanUp() {
        // Does nothing by default.
    }

    // ---------- Interfaces that can be implemented to take action on each test state.

    /**
     * Called when {@link #testRunStarted(Description)} is called.
     *
     * @param runData structure where metrics can be put.
     * @param description the {@link Description} for the run about to start.
     */
    public void onTestRunStart(DataRecord runData, Description description) {
        // Does nothing
    }

    /**
     * Called when {@link #testRunFinished(Result result)} is called.
     *
     * @param runData structure where metrics can be put.
     * @param result the {@link Result} for the run coming from the runner.
     */
    public void onTestRunEnd(DataRecord runData, Result result) {
        // Does nothing
    }

    /**
     * Called when {@link #testStarted(Description)} is called.
     *
     * @param testData structure where metrics can be put.
     * @param description the {@link Description} for the test case about to start.
     */
    public void onTestStart(DataRecord testData, Description description) {
        // Does nothing
    }

    /**
     * Called when {@link #testFailure(Failure)} is called.
     *
     * @param testData structure where metrics can be put.
     * @param description the {@link Description} for the test case that just failed.
     * @param failure the {@link Failure} describing the failure.
     */
    public void onTestFail(DataRecord testData, Description description, Failure failure) {
        // Does nothing
    }

    /**
     * Called when {@link #testFinished(Description)} is called.
     *
     * @param testData structure where metrics can be put.
     * @param description the {@link Description} of the test coming from the runner.
     */
    public void onTestEnd(DataRecord testData, Description description) {
        // Does nothing
    }

    /**
     * To add listener-specific extra args, implement this method in the sub class and add the
     * listener specific args.
     */
    public void setupAdditionalArgs() {
        // NO-OP by default
    }

    /**
     * Turn executeShellCommand into a blocking operation.
     *
     * @param command shell command to be executed.
     * @return byte array of execution result
     */
    public byte[] executeCommandBlocking(String command) {
        try (InputStream is =
                        new ParcelFileDescriptor.AutoCloseInputStream(
                                getInstrumentation()
                                        .getUiAutomation()
                                        .executeShellCommand(command));
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[BUFFER_SIZE];
            int length;
            while ((length = is.read(buf)) >= 0) {
                out.write(buf, 0, length);
            }
            return out.toByteArray();
        } catch (IOException e) {
            Log.e(getTag(), "Error executing: " + command, e);
            return null;
        }
    }

    private boolean fileExists(File file) {
        final byte[] cmdOut = executeCommandBlocking("ls -d " + file.getAbsolutePath());
        return cmdOut != null && cmdOut.length > 0;
    }

    /**
     * Create a directory inside external storage or the app under test's cache directory, and
     * optionally empty it.
     *
     * @param dir relative path to the dir to be created.
     * @param empty whether to empty the new dirctory.
     * @return directory file created
     */
    public File createDirectory(String dir, boolean empty) {
        File rootDir = Environment.getExternalStorageDirectory();
        if (mUseTemporaryStorage) {
            rootDir = new File(TEMPORARY_STORAGE_PATH);
            Log.i(
                    getTag(),
                    String.format(
                            "Using temporary directory to store collector artifacts: %s", rootDir));
        }
        File destDir = new File(rootDir, dir);
        if (empty) {
            executeCommandBlocking("rm -rf " + destDir.getAbsolutePath());
        }
        if (!fileExists(destDir)) {
            executeCommandBlocking("mkdir -p " + destDir.getAbsolutePath());
        }
        if (!fileExists(destDir)) {
            Log.e(getTag(), "Unable to create dir: " + destDir.getAbsolutePath());
            return null;
        }
        return destDir;
    }

    /**
     * Create a directory inside external storage, and empty it.
     *
     * @param dir full path to the dir to be created.
     * @return directory file created
     */
    public File createAndEmptyDirectory(String dir) {
        return createDirectory(dir, true);
    }

    /**
     * Get an OutputStream to a file using the shell.
     *
     * <p>This allows tests to write to files without requiring storage permissions, which is in
     * particular useful when testing apps that should not have the permission.
     *
     * @param file The file where the OutputStream should write to. Will be deleted if existing.
     * @return A stream to write to the file.
     */
    public OutputStream getOutputStreamViaShell(File file) throws IOException {
        if (fileExists(file)) {
            Log.w(getTag(), String.format("File exists: %s", file.getAbsolutePath()));
            recursiveDelete(file);
        }

        final ParcelFileDescriptor[] fds =
                getInstrumentation().getUiAutomation().executeShellCommandRw("sh");

        fds[0].close();
        final ParcelFileDescriptor stdin = fds[1];
        final OutputStream os = new ParcelFileDescriptor.AutoCloseOutputStream(stdin);

        final String cmd = "cat > " + file.getAbsolutePath() + "\n";
        os.write(cmd.getBytes(StandardCharsets.UTF_8));

        return os;
    }

    /**
     * Delete a directory and all the files inside.
     *
     * @param rootDir the {@link File} directory or file to delete.
     */
    public void recursiveDelete(File rootDir) {
        if (rootDir != null) {
            executeCommandBlocking("rm -r " + rootDir.getAbsolutePath());
        }
    }

    /** Sets whether metrics should be reported directly to instrumentation results. */
    public final void setReportAsInstrumentationResults(boolean enabled) {
        mReportAsInstrumentationResults = enabled;
    }

    public final DataRecord getRunData() {
        if (mRunData == null) {
            mRunData = createDataRecord();
        }
        return mRunData;
    }

    public final DataRecord getTestData() {
        if (mTestData == null) {
            mTestData = createDataRecord();
        }
        return mTestData;
    }

    /** Returns the name of the current class to be used as a logging tag. */
    String getTag() {
        return this.getClass().getName();
    }

    /** Returns the bundle containing the instrumentation arguments. */
    protected final Bundle getArgsBundle() {
        if (mArgsBundle == null) {
            mArgsBundle = InstrumentationRegistry.getArguments();
        }
        return mArgsBundle;
    }

    protected void parseArguments() {
        Bundle args = getArgsBundle();
        // First filter the arguments with the alias
        filterAlias(args);
        // Handle filtering
        String includeGroup = args.getString(INCLUDE_FILTER_GROUP_KEY);
        String excludeGroup = args.getString(EXCLUDE_FILTER_GROUP_KEY);
        if (includeGroup != null) {
            mIncludeFilters.addAll(Arrays.asList(includeGroup.split(",")));
        }
        if (excludeGroup != null) {
            mExcludeFilters.addAll(Arrays.asList(excludeGroup.split(",")));
        }
        mCollectIterationInterval =
                Integer.parseInt(
                        args.getString(
                                COLLECT_ITERATION_INTERVAL,
                                String.valueOf(DEFAULT_COLLECT_INTERVAL)));
        mSkipMetricUntilIteration =
                Integer.parseInt(
                        args.getString(
                                SKIP_METRIC_UNTIL_ITERATION,
                                String.valueOf(SKIP_UNTIL_DEFAULT_ITERATION)));
        mPreWarmingIterations =
                Integer.parseInt(args.getString(PRE_WARMING_ITERATIONS_KEY, String.valueOf(0)));

        if (mCollectIterationInterval < 1) {
            Log.i(
                    getTag(),
                    "Metric collection iteration interval cannot be less than 1."
                            + "Switching to collect for all the iterations.");
            // Reset to collect for all the iterations.
            mCollectIterationInterval = 1;
        }
        final Boolean logOnly = getBooleanArg(ARGUMENT_LOG_ONLY, false);
        final Boolean disableMetricCollection =
                getBooleanArg(ARGUMENT_DISABLE_METRIC_COLLECTION, false);
        mDisableMetricCollection = logOnly || disableMetricCollection;

        mUseTemporaryStorage = getBooleanArg(ARGUMENT_USE_TEMPORARY_STORAGE, false);
    }

    private Boolean getBooleanArg(String key, Boolean defaultValue) {
        Bundle args = getArgsBundle();
        String value = args.getString(key);
        if (value == null) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }

    /**
     * Filter the alias-ed options from the bundle, each implementation of BaseMetricListener will
     * have its own list of arguments. TODO: Split the filtering logic outside the collector class
     * in a utility/helper.
     */
    private void filterAlias(Bundle bundle) {
        Set<String> keySet = new HashSet<>(bundle.keySet());
        OptionClass optionClass = this.getClass().getAnnotation(OptionClass.class);
        if (optionClass == null) {
            // No @OptionClass was specified, remove all alias-ed options.
            for (String key : keySet) {
                if (key.indexOf(NAMESPACE_SEPARATOR) != -1) {
                    bundle.remove(key);
                }
            }
            return;
        }
        // Alias is a required field so if OptionClass is set, alias is set.
        String alias = optionClass.alias();
        for (String key : keySet) {
            if (key.indexOf(NAMESPACE_SEPARATOR) == -1) {
                continue;
            }
            String optionAlias = key.split(NAMESPACE_SEPARATOR)[0];
            if (alias.equals(optionAlias)) {
                // Place the option again, without alias.
                String optionName = key.split(NAMESPACE_SEPARATOR)[1];
                bundle.putString(optionName, bundle.getString(key));
                bundle.remove(key);
            } else {
                // Remove other aliases.
                bundle.remove(key);
            }
        }
    }

    /**
     * Helper to decide whether the collector should run or not against the test case.
     *
     * @param desc The {@link Description} of the method.
     * @return True if the collector should run.
     */
    private boolean shouldRun(Description desc) {
        if (isPreWarmingIteration(desc)) {
            return false;
        }

        if (isAdditionalArtifactIteration(desc)) {
            return isCollectorEnabledForAdditionalIteration();
        }

        if (mDisableMetricCollection) {
            return false;
        }

        MetricOption annotation = desc.getAnnotation(MetricOption.class);
        List<String> groups = new ArrayList<>();
        if (annotation != null) {
            String group = annotation.group();
            groups.addAll(Arrays.asList(group.split(",")));
        }
        if (!mExcludeFilters.isEmpty()) {
            for (String group : groups) {
                // Exclude filters has priority, if any of the group is excluded, exclude the method
                if (mExcludeFilters.contains(group)) {
                    return false;
                }
            }
        }
        // If we have include filters, we can only run what's part of them.
        if (!mIncludeFilters.isEmpty()) {
            for (String group : groups) {
                if (mIncludeFilters.contains(group)) {
                    return true;
                }
            }
            // We have include filter and did not match them.
            return false;
        }

        // Skip metric collection if current iteration is lesser than or equal to
        // given skip until iteration count.
        // mTestIdInvocationCount uses 1 indexing.
        if (mTestIdInvocationCount.containsKey(desc.toString())
                && mTestIdInvocationCount.get(desc.toString()) <= mSkipMetricUntilIteration) {
            Log.i(
                    getTag(),
                    String.format(
                            "Skipping metric collection. Current iteration is %d."
                                    + "Requested to skip metric until %d",
                            mTestIdInvocationCount.get(desc.toString()),
                            mSkipMetricUntilIteration));
            return false;
        }

        // Check for iteration interval metric collection criteria.
        if (mTestIdInvocationCount.containsKey(desc.toString())
                && (mTestIdInvocationCount.get(desc.toString()) % mCollectIterationInterval != 0)) {
            return false;
        }
        return true;
    }

    /**
     * Checks if the current iteration is the pre-warming iteration.
     *
     * <p>The pre-warming iteration runs before all the target iterations and is enabled via {@link
     * #PRE_WARMING_ITERATIONS_OPTION}.
     *
     * <p><strong>Deduplication Suffix Note:</strong> When iteration renaming is enabled, the
     * pre-warming iteration is named with a non-numeric suffix (e.g. {@code testMethod$prewarm}
     * instead of {@code testMethod$0}). This prevents Tradefed's {@code MetricUtility} from
     * stripping the iteration suffix and grouping the pre-warming run under the main test case,
     * which would otherwise incorrectly increment the divisor count and corrupt the
     * mean-across-iterations calculations for performance metrics.
     */
    private boolean isPreWarmingIteration(Description desc) {
        for (Annotation annotation : desc.getAnnotations()) {
            if (annotation instanceof IterationMetadata) {
                return ((IterationMetadata) annotation).isPreWarm();
            }
        }
        int count = mTestIdInvocationCount.getOrDefault(desc.toString(), 0);
        return count <= mPreWarmingIterations;
    }

    /**
     * Checks if the current iteration is the additional artifact-only iteration.
     *
     * <p>The additional iteration runs after all target iterations have completed (i.e. as
     * iteration {@code targetIterations + 1}) and is enabled via {@link
     * #ADDITIONAL_ARTIFACT_ITERATION_OPTION}.
     *
     * <p><strong>Deduplication Suffix Note:</strong> When iteration renaming is enabled, the
     * additional iteration is named with a non-numeric suffix (e.g. {@code testMethod$additional}
     * instead of {@code testMethod$11}). This prevents Tradefed's {@code MetricUtility} from
     * stripping the iteration suffix and grouping the extra run under the main test case, which
     * would otherwise incorrectly increment the divisor count and corrupt the
     * mean-across-iterations calculations for performance metrics.
     */
    private boolean isAdditionalArtifactIteration(Description desc) {
        for (Annotation annotation : desc.getAnnotations()) {
            if (annotation instanceof IterationMetadata) {
                return ((IterationMetadata) annotation).isAdditional();
            }
        }
        return false;
    }

    private boolean isCollectorEnabledForAdditionalIteration() {
        Bundle args = getArgsBundle();
        String collectorsStr = args.getString(ADDITIONAL_ITERATION_COLLECTORS_OPTION, "");
        if (collectorsStr.isEmpty()) {
            return false;
        }
        List<String> collectors = Arrays.asList(collectorsStr.split(","));

        String simpleName = this.getClass().getSimpleName();
        String fullName = this.getClass().getName();

        if (collectors.contains(simpleName) || collectors.contains(fullName)) {
            return true;
        }

        OptionClass optionClass = this.getClass().getAnnotation(OptionClass.class);
        if (optionClass != null && collectors.contains(optionClass.alias())) {
            return true;
        }

        return false;
    }

    /**
     * Returns target test iteration number excluding pre-warming runs, or 0 if it is a pre-warming,
     * additional artifact, or unexecuted run.
     */
    protected int getIteration(Description description) {
        return getTargetIteration(description, getArgsBundle(), mTestIdInvocationCount);
    }

    /**
     * Public helper to calculate target test iteration excluding pre-warming and additional
     * artifact runs. Useful for external test rules that do not inherit from BaseMetricListener.
     */
    public static int getTargetIteration(
            Description description, Bundle args, Map<String, Integer> invocationCount) {
        int preWarmingCount = Integer.parseInt(args.getString(PRE_WARMING_ITERATIONS_KEY, "0"));
        for (Annotation annotation : description.getAnnotations()) {
            if (annotation instanceof IterationMetadata) {
                IterationMetadata metadata = (IterationMetadata) annotation;
                if (metadata.isPreWarm() || metadata.isAdditional()) {
                    return 0;
                }
                return Math.max(1, metadata.getIteration() - preWarmingCount);
            }
        }
        int count = invocationCount.getOrDefault(description.toString(), 0);
        if (count <= preWarmingCount) {
            return 0;
        }
        return count - preWarmingCount;
    }

    /**
     * Special metadata annotation object that could indicate the original iteration number. It
     * could be useful to retrieve the iteration number for a test if the test was renamed to
     * include iteration number in the name.
     */
    public static class IterationMetadata implements Annotation {

        private final int mIteration;
        private final boolean mIsAdditional;
        private final boolean mIsPreWarm;

        public IterationMetadata(int iteration) {
            this(iteration, false);
        }

        public IterationMetadata(int iteration, boolean isAdditional) {
            this(iteration, isAdditional, false);
        }

        public IterationMetadata(int iteration, boolean isAdditional, boolean isPreWarm) {
            mIteration = iteration;
            mIsAdditional = isAdditional;
            mIsPreWarm = isPreWarm;
        }

        public int getIteration() {
            return mIteration;
        }

        public boolean isAdditional() {
            return mIsAdditional;
        }

        public boolean isPreWarm() {
            return mIsPreWarm;
        }

        @Override
        public Class<? extends Annotation> annotationType() {
            return IterationMetadata.class;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof IterationMetadata that)) return false;
            return mIteration == that.mIteration
                    && mIsAdditional == that.mIsAdditional
                    && mIsPreWarm == that.mIsPreWarm;
        }

        @Override
        public int hashCode() {
            return Objects.hash(mIteration, mIsAdditional, mIsPreWarm);
        }
    }
}
