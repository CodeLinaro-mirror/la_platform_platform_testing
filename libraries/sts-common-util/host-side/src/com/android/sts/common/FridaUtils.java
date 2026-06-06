/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.sts.common;

import static com.android.sts.common.CommandUtil.runAndCheck;
import static com.android.sts.common.SystemUtil.poll;
import static com.android.tradefed.util.FileUtil.createNamedTempDir;

import static java.util.stream.Collectors.toList;

import com.android.compatibility.common.tradefed.build.CompatibilityBuildHelper;
import com.android.sts.common.GitHubUtils.GitHubRepo;
import com.android.sts.common.util.FridaUtilsBusinessLogicHandler;
import com.android.tradefed.build.BuildRetrievalError;
import com.android.tradefed.build.FileDownloadCache;
import com.android.tradefed.build.FileDownloadCacheFactory;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.targetprep.BaseTargetPreparer;
import com.android.tradefed.targetprep.TargetSetupError;
import com.android.tradefed.util.RunUtil;

import com.google.gson.JsonParseException;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** AutoCloseable that downloads and push frida and scripts to device and cleans up when done */
@OptionClass(alias = "frida-preparer")
public class FridaUtils extends BaseTargetPreparer implements AutoCloseable {
    private static final Object LOCK_SETUP = new Object(); // Locks setUpFrida
    private static final String PRODUCT_CPU_ABI_KEY = "ro.product.cpu.abi";
    private static final String PRODUCT_CPU_ABILIST_KEY = "ro.product.cpu.abilist";
    private static final String FRIDA_PACKAGE = "frida-inject";
    private static final String FRIDA_OS = "android";
    private static final String TMP_PATH = "/data/local/tmp/";
    private static final String FRIDA_OWNER_AND_REPO = "frida";
    private static final String FALLBACK_VERSION = "16.7.19";
    private static final String NODE_INSTALLATION_DIR = "frida_node_installation";
    private static final String FRIDA_VERSION_LITERAL = "version";
    private static final int MIN_FRIDA_VERSION_REQUIRING_NODEJS = 17;
    private static final String JAVA_BRIDGE_MARKER = "Java.perform";
    private static final String JS_FILE_EXTENSION = ".js";

    // Regex using named capture groups to parse Frida versions (e.g., "16.7.19")
    private static final Pattern FRIDA_VERSION_PATTERN =
            Pattern.compile("(?<major>\\d+)\\.(?<minor>\\d+)\\.(?<patch>\\d+)");

    // Default value as per fridaAssetTemplate.gcl
    private static final String FRIDA_FILE_NAME_TEMPLATE = "{0}-{1}-{2}-{3}.xz";

    private static final Map<String, FridaUtils> DEVICE_FRIDA_UTILS_MAP = new HashMap<>();
    private List<String> mFridaFiles = new ArrayList<>();
    private String mFridaAbi;
    private ITestDevice mDevice;
    private CompatibilityBuildHelper mBuildHelper;
    private String mRemoteFridaExeName;
    private Map<Integer, Integer> mTargetPidsToFridaPids = new HashMap<>();
    private Nodejs mNodeJs;
    private Optional<Integer> mFridaInjectMajorVersion = Optional.empty();

    @Option(name = "frida-url", description = "Custom url for frida-inject xz download.")
    private String mCustomFridaUrl = null;

    @Option(
            name = "node-url",
            description =
                    "Custom url for node binary download. Example:"
                            + " https://nodejs.org/dist/v20.18.0/node-v20.18.0-linux-x64.tar.xz")
    private String mCustomNodeBinaryUrl = null;

    /** Helper class to parse and compare Frida version strings. */
    private static class FridaInjectVersion implements Comparable<FridaInjectVersion> {
        final int mMajor;
        final int mMinor;
        final int mPatch;
        final String mRawVersion;

        FridaInjectVersion(int major, int minor, int patch, String rawVersion) {
            this.mMajor = major;
            this.mMinor = minor;
            this.mPatch = patch;
            this.mRawVersion = rawVersion;
        }

        static FridaInjectVersion parse(String versionStr) {
            Matcher matcher = FRIDA_VERSION_PATTERN.matcher(versionStr);
            if (matcher.find()) {
                return new FridaInjectVersion(
                        Integer.parseInt(matcher.group("major")),
                        Integer.parseInt(matcher.group("minor")),
                        Integer.parseInt(matcher.group("patch")),
                        matcher.group(0));
            }
            return null;
        }

        @Override
        public int compareTo(FridaInjectVersion other) {
            int res = Integer.compare(this.mMajor, other.mMajor);
            if (res != 0) {
                return res;
            }
            res = Integer.compare(this.mMinor, other.mMinor);
            if (res != 0) {
                return res;
            }
            return Integer.compare(this.mPatch, other.mPatch);
        }

        @Override
        public String toString() {
            return mRawVersion;
        }
    }

    @Override
    public void setUp(TestInformation testInformation) throws TargetSetupError {
        ITestDevice device = testInformation.getDevice();
        String deviceSerialNum = device.getSerialNumber();
        try {
            if (!DEVICE_FRIDA_UTILS_MAP.containsKey(deviceSerialNum)) {
                setUpFrida(device, testInformation.getBuildInfo(), Optional.empty());
                DEVICE_FRIDA_UTILS_MAP.put(deviceSerialNum, this);
            }
            Boolean fridaVersionRequiresNodejs =
                    mFridaInjectMajorVersion
                            .filter(
                                    fridaVersion ->
                                            fridaVersion >= MIN_FRIDA_VERSION_REQUIRING_NODEJS)
                            .isPresent();
            if (fridaVersionRequiresNodejs) {
                try {
                    Path installationPath = Paths.get(NODE_INSTALLATION_DIR);
                    Optional<URL> customNodeUrlOpt = Optional.empty();
                    if (mCustomNodeBinaryUrl != null) {
                        customNodeUrlOpt = Optional.of(new URI(mCustomNodeBinaryUrl).toURL());
                    }
                    mNodeJs = new Nodejs(installationPath, customNodeUrlOpt);
                } catch (IOException | URISyntaxException | BuildRetrievalError | JSONException e) {
                    // Handle infrastructure failure and fall back to legacy version
                    triggerFridaFallback(testInformation, e);
                }
            }
        } catch (Exception e) {
            throw new TargetSetupError(
                    "Set up failed for device: " + deviceSerialNum,
                    e,
                    device.getDeviceDescriptor(),
                    false /* deviceSide */);
        }
    }

    /** Log failure and fall back to the threshold Frida version if Node.js setup fails. */
    private void triggerFridaFallback(TestInformation testInfo, Exception cause)
            throws DeviceNotAvailableException, UnsupportedOperationException, IOException,
                    URISyntaxException, BuildRetrievalError, TargetSetupError {
        CLog.e(
                "Node.js environment setup for Frida %d failed. Falling back to legacy Frida"
                        + " version %s. TypeScript compilation will be unavailable.",
                MIN_FRIDA_VERSION_REQUIRING_NODEJS, FALLBACK_VERSION);
        CLog.e(cause);
        setUpFrida(testInfo.getDevice(), testInfo.getBuildInfo(), Optional.of(FALLBACK_VERSION));
    }

    /**
     * Set up Frida on the device.
     *
     * @param device the test device
     * @param buildInfo the build info
     * @param versionOverride an optional specific version to force (e.g., FALLBACK_VERSION)
     */
    private void setUpFrida(
            ITestDevice device, IBuildInfo buildInfo, Optional<String> versionOverride)
            throws DeviceNotAvailableException, UnsupportedOperationException, IOException,
                    URISyntaxException, BuildRetrievalError, TargetSetupError {
        synchronized (LOCK_SETUP) {
            this.mDevice = device;
            this.mBuildHelper = new CompatibilityBuildHelper(buildInfo);

            // Figure out which version we should be using
            Optional<String> releaseTagName =
                    versionOverride.or(FridaUtilsBusinessLogicHandler::getFridaVersion);

            // Figure out which Frida arch we should be using for our device
            mFridaAbi = getFridaAbiFor(device);
            String fridaExeName =
                    String.format(
                            "%s-%s-%s-%s",
                            FRIDA_PACKAGE, FRIDA_VERSION_LITERAL, FRIDA_OS, mFridaAbi);

            if (versionOverride.isEmpty()) {
                try {
                    // Preference order for sourcing frida binary:
                    // pre-existing or manually downloaded > custom url > GitHub.
                    File localFridaExe = mBuildHelper.getTestFile(fridaExeName);
                    CLog.d("%s found at %s", fridaExeName, localFridaExe.getCanonicalPath());
                    pushAndCheckVersion(localFridaExe);
                    return; // Early exit on success
                } catch (FileNotFoundException | TargetSetupError e) {
                    CLog.d(
                            "Local Frida binary check failed or version mismatch. Proceeding to"
                                    + " download. Exception: %s",
                            e.getMessage());
                }
            }

            try {
                String fridaUrl =
                        mCustomFridaUrl != null
                                ? mCustomFridaUrl
                                : getFridaDownloadUrl(releaseTagName);

                CLog.d(
                        "Downloading Frida from %s url = %s",
                        mCustomFridaUrl != null ? "custom" : "latest", fridaUrl);

                File localFridaExe = new File(mBuildHelper.getTestsDir(), fridaExeName);
                FileDownloadCache fileDownloadCache =
                        FileDownloadCacheFactory.getInstance()
                                .getCache(createNamedTempDir("frida_cache"));

                fileDownloadCache.fetchRemoteFile(new ArchiveDownloader(), fridaUrl, localFridaExe);
                pushAndCheckVersion(localFridaExe);
            } catch (BuildRetrievalError | IOException | URISyntaxException e) {
                // In case download fails, provide instructions for manual setup.
                showManualSetupInstructions(e, null);
            }
        }
    }

    private void pushAndCheckVersion(File localFridaExe)
            throws DeviceNotAvailableException, IOException, TargetSetupError {
        // Upload Frida binary to device
        mRemoteFridaExeName = new File(TMP_PATH, localFridaExe.getName()).getCanonicalPath();
        mDevice.pushFile(localFridaExe, mRemoteFridaExeName);
        runAndCheck(mDevice, String.format("chmod a+x '%s'", mRemoteFridaExeName));
        mFridaFiles.add(mRemoteFridaExeName);
        if (!mDevice.doesFileExist(mRemoteFridaExeName.toString())) {
            throw new TargetSetupError("Failed to push Frida into the device");
        }

        // Throw if the version threshold is not met
        meetsVersionThreshold();
        CLog.d(
                "Frida is installed at %s in the device:%s",
                mRemoteFridaExeName, mDevice.getSerialNumber());
    }

    /**
     * Find out which Frida binary we need and download it if needed.
     *
     * @param device device to use Frida on
     * @param buildInfo test device build info (from test.getBuild())
     * @return FridaUtils object that can be used to run Frida scripts with
     */
    public static FridaUtils withFrida(ITestDevice device, IBuildInfo buildInfo) {
        String deviceSerialNum = device.getSerialNumber();
        if (DEVICE_FRIDA_UTILS_MAP.containsKey(deviceSerialNum)) {
            return DEVICE_FRIDA_UTILS_MAP.get(deviceSerialNum);
        }
        throw new IllegalStateException(
                "Unable to find FridaUtils object for device: " + deviceSerialNum);
    }

    /**
     * Upload and run frida script on given process.
     *
     * @param fridaJsScriptContent Content of the Frida JS script. Note: this is not a file name
     * @param targetProcessPid PID of the process to attach Frida to
     * @return ByteArrayOutputStream containing stdout and stderr of frida command
     */
    public ByteArrayOutputStream withFridaScript(
            final String fridaJsScriptContent, int targetProcessPid)
            throws DeviceNotAvailableException, FileNotFoundException, IOException,
                    TimeoutException, InterruptedException {
        return withFridaScript(fridaJsScriptContent, targetProcessPid, false);
    }

    private boolean isFridaNativeScript(String script) {
        return !script.contains(JAVA_BRIDGE_MARKER);
    }

    /**
     * Upload and run frida script on given process.
     *
     * @param fridaJsScriptContent Content of the Frida JS script. Note: this is not a file name
     * @param targetProcessPid PID of the process to attach Frida to
     * @param allowMultipleFridaProcess allows multiple Frida processes when true
     * @return ByteArrayOutputStream containing stdout and stderr of frida command
     */
    public ByteArrayOutputStream withFridaScript(
            String fridaJsScriptContent, int targetProcessPid, boolean allowMultipleFridaProcess)
            throws DeviceNotAvailableException, FileNotFoundException, IOException,
                    TimeoutException, InterruptedException {
        if (!(mTargetPidsToFridaPids.isEmpty() || allowMultipleFridaProcess)) {
            throw new RuntimeException(
                    "Multiple Frida processes are disabled, set allowMultipleFridaProcess to"
                            + " enable multiple frida processes");
        }
        if (mTargetPidsToFridaPids.containsKey(targetProcessPid)) {
            throw new RuntimeException(
                    "Frida is already attached to process with PID:" + targetProcessPid);
        }

        // Upload Frida script to device
        mDevice.enableAdbRoot();
        String uuid = UUID.randomUUID().toString();
        String remoteFridaJsScriptName =
                new File(TMP_PATH, Nodejs.FILE_PREFIX + uuid + JS_FILE_EXTENSION)
                        .getCanonicalPath();

        // For Frida 17+, compile TypeScript source using frida-compile before pushing
        // Exclude frida native scripts as frida native scripts does not require compilation
        boolean shouldCompile =
                mFridaInjectMajorVersion
                                .filter(
                                        fridaVersion ->
                                                fridaVersion >= MIN_FRIDA_VERSION_REQUIRING_NODEJS)
                                .isPresent()
                        && !isFridaNativeScript(fridaJsScriptContent);
        if (shouldCompile) {
            try (Nodejs.CompiledFridaScript compiled =
                    mNodeJs.compileTypeScript(fridaJsScriptContent)) {
                // Push compiled java script to device
                mDevice.pushFile(compiled.getJsFile(), remoteFridaJsScriptName);
            } catch (Exception e) {
                throw new RuntimeException(
                        "Failed to compile and push Frida script using frida-compile", e);
            }
        } else {
            // For older versions, directly push raw JavaScript string
            mDevice.pushString(fridaJsScriptContent, remoteFridaJsScriptName);
        }
        mFridaFiles.add(remoteFridaJsScriptName);

        // Execute Frida, binding to given PID, in the background
        ByteArrayOutputStream output =
                runFrida(
                        List.of(
                                "-p",
                                String.valueOf(targetProcessPid),
                                "-s",
                                remoteFridaJsScriptName,
                                "--runtime=v8"));

        // Frida can fail to attach after a short pause so wait for that
        TimeUnit.SECONDS.sleep(5);
        try {
            Map<Integer, String> fridaProcessPids =
                    ProcessUtil.waitProcessRunning(
                            mDevice, "^" + mRemoteFridaExeName + ".-p." + targetProcessPid);
            if (fridaProcessPids.isEmpty()) {
                throw new RuntimeException(
                        "Frida process not found for target PID:" + targetProcessPid);
            }

            // Store target process pid and Frida process pid in mTargetPidsToFridaPids
            mTargetPidsToFridaPids.put(
                    targetProcessPid, fridaProcessPids.keySet().iterator().next());
        } catch (Exception e) {
            CLog.e(e);
            CLog.e("Frida attach output: %s", output.toString(StandardCharsets.UTF_8));
            throw e;
        }
        return output;
    }

    @Override
    /* Kill all running Frida processes. */
    public void close() throws DeviceNotAvailableException, TimeoutException {
        mDevice.enableAdbRoot();
        for (Integer pid : mTargetPidsToFridaPids.values()) {
            CLog.e("Killing frida pid: " + pid);
            try {
                ProcessUtil.killPid(mDevice, pid.intValue(), 10_000L);
            } catch (ProcessUtil.KillException e) {
                if (e.getReason() != ProcessUtil.KillException.Reason.NO_SUCH_PROCESS) {
                    CLog.e(e);
                }
            }
        }
        mTargetPidsToFridaPids.clear(); // Remove killed pids from mTargetPidsToFridaPids
        mDevice.disableAdbRoot();
    }

    @Override
    /* Delete Frida files from device and remove FridaUtils object from DEVICE_FRIDA_UTILS_MAP */
    public void tearDown(TestInformation testInformation, Throwable e) {
        try {
            for (String file : mFridaFiles) {
                testInformation.getDevice().deleteFile(file);
            }
            mFridaFiles.clear();
            DEVICE_FRIDA_UTILS_MAP.remove(testInformation.getDevice().getSerialNumber());
        } catch (Exception ignore) {
            // Ignore exceptions while cleanup
        }
    }

    /**
     * Return the best ABI of Frida that we should download for given device.
     *
     * <p>Throw UnsupportedOperationException if Frida does not support device's ABI.
     */
    private String getFridaAbiFor(ITestDevice device)
            throws DeviceNotAvailableException, UnsupportedOperationException {
        for (String abi : getSupportedAbis(device)) {
            if (abi.startsWith("arm64")) {
                return "arm64";
            } else if (abi.startsWith("armeabi")) {
                return "arm";
            } else if (abi.startsWith("x86_64")) {
                return "x86_64";
            } else if (abi.startsWith("x86")) {
                return "x86";
            }
        }
        throw new UnsupportedOperationException(
                String.format("Device %s is not supported by Frida", device.getSerialNumber()));
    }

    /* Return a list of supported ABIs by the device in order of preference. */
    private List<String> getSupportedAbis(ITestDevice device) throws DeviceNotAvailableException {
        String primaryAbi = device.getProperty(PRODUCT_CPU_ABI_KEY);
        String[] supportedAbis = device.getProperty(PRODUCT_CPU_ABILIST_KEY).split(",");
        return Stream.concat(Stream.of(primaryAbi), Arrays.stream(supportedAbis))
                .distinct()
                .collect(toList());
    }

    private ByteArrayOutputStream runFrida(List<String> args)
            throws DeviceNotAvailableException, IOException {
        mDevice.enableAdbRoot();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        List<String> cmd =
                new ArrayList<>(
                        List.of(
                                "adb",
                                "-s",
                                mDevice.getSerialNumber(),
                                "shell",
                                mRemoteFridaExeName));
        cmd.addAll(args);
        RunUtil.getDefault().runCmdInBackground(cmd, output);
        return output;
    }

    private void meetsVersionThreshold()
            throws IOException, IllegalArgumentException, DeviceNotAvailableException,
                    TargetSetupError {
        // Get version from Frida binary
        ByteArrayOutputStream output =
                runFrida(List.of("--version", "2>/dev/null" /* discard stderr */));
        poll(() -> output.size() > 0);
        final String rawOutput = output.toString(StandardCharsets.UTF_8).trim();
        CLog.d("Output of frida version query command is: %s", rawOutput);

        // Extract the version string while discarding any SELinux warnings.
        FridaInjectVersion currentVersion = FridaInjectVersion.parse(rawOutput);
        if (currentVersion == null) {
            throw new TargetSetupError(
                    "Unable to get the Frida version. Please run the Frida binary with '--version'"
                            + " on the device and check for any SELinux policy errors. To disable"
                            + " SELinux, use the command: 'adb shell setenforce 0'.");
        }
        mFridaInjectMajorVersion = Optional.of(currentVersion.mMajor);

        // Get version threshold
        Optional<String> minVersionFromBl = FridaUtilsBusinessLogicHandler.getFridaVersion();
        String versionThreshold = minVersionFromBl.orElse(FALLBACK_VERSION);
        FridaInjectVersion thresholdVersion = FridaInjectVersion.parse(versionThreshold);

        // Throw if threshold is not met
        if (thresholdVersion != null && currentVersion.compareTo(thresholdVersion) < 0) {
            throw new TargetSetupError(
                    String.format(
                            "Minimum version required is %s. Current version is %s.",
                            versionThreshold.toString(), currentVersion.toString()));
        }
    }

    private void showManualSetupInstructions(Exception e, String fridaUrl)
            throws FileNotFoundException, TargetSetupError {
        throw new TargetSetupError(
                String.format(
                        "Could not download Frida. Please manually download %s and extract to '%s'"
                            + " renaming the extracted file to '%s' exactly. Incorrect naming will"
                            + " cause a setup failure. If this issue persists, please review the"
                            + " error details below for further clarity.",
                        fridaUrl != null
                                ? fridaUrl
                                : String.format(
                                        "the latest '%s-x.x.x-%s-%s.xz' from"
                                                + " https://github.com/%4$s/%4$s/releases",
                                        FRIDA_PACKAGE, FRIDA_OS, mFridaAbi, FRIDA_OWNER_AND_REPO),
                        mBuildHelper.getTestsDir(),
                        String.format(
                                "%s-%s-%s-%s",
                                FRIDA_PACKAGE, FRIDA_VERSION_LITERAL, FRIDA_OS, mFridaAbi)),
                e,
                mDevice.getDeviceDescriptor(),
                false /* deviceSide */);
    }

    private String getFridaDownloadUrl(Optional<String> releaseTagName)
            throws IOException, JsonParseException, MalformedURLException, URISyntaxException {
        String fridaFileNameTemplate = FridaUtilsBusinessLogicHandler.getFridaFilenameTemplate();
        String name =
                MessageFormat.format(
                        fridaFileNameTemplate != null
                                ? fridaFileNameTemplate
                                : FRIDA_FILE_NAME_TEMPLATE,
                        FRIDA_PACKAGE,
                        releaseTagName.isPresent() ? releaseTagName.get() : "(.*.)",
                        FRIDA_OS,
                        mFridaAbi);

        // Get the map of frida asset names to the download uris
        Map<String, URI> fridaAssetNameToUri =
                new GitHubRepo(FRIDA_OWNER_AND_REPO, FRIDA_OWNER_AND_REPO)
                        .getReleaseAssetUris(releaseTagName);

        // Get the download url from 'fridaAssetNameToUri' map
        for (Map.Entry<String, URI> entry : fridaAssetNameToUri.entrySet()) {
            Matcher matcher = Pattern.compile(name).matcher(entry.getKey());
            if (matcher.matches()) {
                return entry.getValue().toString();
            }
        }
        throw new RuntimeException("Could not fetch frida download url");
    }
}
