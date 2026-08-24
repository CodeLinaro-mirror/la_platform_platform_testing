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

package com.android.testing.unified;

import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.testtype.junit4.BaseHostJUnit4Test;

import org.junit.After;
import org.junit.Before;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriverService;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class UnifiedTestWorkflow extends BaseHostJUnit4Test {
    private ChromeDriverService mService;
    private WebDriver mDriver;
    private WebUiHelper mWebUi;
    private NativeUiHelper mNativeUi;
    private File mHelperApk;
    private ChromeDriverResource mChromeDriverResource;
    private String mInstalledPackageName;
    private boolean mHelperApkInstalled = false;

    /** Subclasses or test methods can set this to true to skip the default setup. */
    protected boolean mSkipSetup = false;

    @Before
    public void setUpUnifiedTestBase() throws Exception {
        if (mSkipSetup) {
            CLog.i("mSkipSetup flag is true. Skipping test setup.");
            return;
        }

        ITestDevice device = getDevice();
        if (device == null) {
            throw new IllegalStateException("Device is not available for test setup.");
        }

        mNativeUi = new NativeUiHelper(device);

        CLog.i("Initializing Unified Native & Selenium Test Framework...");

        CLog.i("Waking up device and dismissing keyguard...");
        String stayOnOut = device.executeShellCommand("svc power stayon true");
        device.executeShellCommand("input keyevent 224");
        String keyguardOut = device.executeShellCommand("wm dismiss-keyguard");
        if (stayOnOut != null && stayOnOut.toLowerCase(Locale.ROOT).contains("error")) {
            CLog.w("svc power stayon produced unexpected output: " + stayOnOut);
        }
        if (keyguardOut != null && keyguardOut.toLowerCase(Locale.ROOT).contains("error")) {
            CLog.w("wm dismiss-keyguard produced unexpected output: " + keyguardOut);
        }

        try {
            ArrayList<Integer> userIds = device.listUsers();
            for (int userId : userIds) {
                CLog.i("Clearing Chrome data for user " + userId);
                device.executeShellCommand("pm clear --user " + userId + " com.android.chrome");
                CLog.i("Granting POST_NOTIFICATIONS permission for user " + userId);
                device.executeShellCommand(
                        "pm grant --user "
                                + userId
                                + " com.android.chrome android.permission.POST_NOTIFICATIONS");
            }
        } catch (Exception e) {
            CLog.w("Failed to clear Chrome data or grant permissions: " + e.getMessage());
        }

        mChromeDriverResource = ChromeDriverFetcher.fetchChromeDriver(device);
        CLog.i(
                "Provisioned ChromeDriver binary at: "
                        + mChromeDriverResource.getExecutable().getAbsolutePath());

        mService =
                new ChromeDriverService.Builder()
                        .usingDriverExecutable(mChromeDriverResource.getExecutable())
                        .usingAnyFreePort()
                        .build();
        if (!mService.isRunning()) {
            mService.start();
        }

        ChromeOptions options = new ChromeOptions();
        options.setExperimentalOption("androidPackage", "com.android.chrome");
        options.setExperimentalOption("androidDeviceSerial", device.getSerialNumber());
        options.setExperimentalOption("androidKeepAppDataDir", true);

        boolean isDesktop = isDesktopDevice(device);
        CLog.i("Device form factor detected as: " + (isDesktop ? "Desktop" : "Mobile"));

        List<String> baseArgs =
                new ArrayList<>(
                        Arrays.asList(
                                "--no-first-run",
                                "--disable-fre",
                                "--no-default-browser-check",
                                "--disable-popup-blocking",
                                "--disable-notifications",
                                "--disable-search-engine-choice-screen",
                                "--enable-experimental-web-platform-features",
                                "--use-fake-device-for-media-stream",
                                "--use-fake-ui-for-media-stream",
                                "--disable-features="
                                        + "PrivacySandboxSettings4,"
                                        + "PrivacySandboxSettings3,"
                                        + "PrivacySandboxSettings2,"
                                        + "PrivacySandboxSettings,"
                                        + "NotificationPromo,"
                                        + "Notifications,"
                                        + "SearchEngineChoiceScreen,"
                                        + "Translate,"
                                        + "OptimizationHints,"
                                        + "CookieConsentPromo,"
                                        + "PrivacySandboxAdsNoticePromo"));

        baseArgs.add("--enable-features=UserMedia");
        if (isDesktop) {
            baseArgs.add("--request-desktop-sites");
        }

        baseArgs.addAll(getAdditionalChromeArguments(device));
        options.addArguments(baseArgs);
        options = configureChromeOptions(device, options);

        mDriver = new RemoteWebDriver(mService.getUrl(), options);
        mWebUi = new WebUiHelper(mDriver);

        File configuredApk = getHelperApk();
        if (configuredApk != null && !mHelperApkInstalled) {
            mHelperApk = getTestInformation().getDependencyFile(configuredApk.getName(), true);
            if (mHelperApk != null && mHelperApk.exists()) {
                CLog.i("Installing Helper APK: " + mHelperApk.getAbsolutePath());
                device.installPackage(mHelperApk, true);
                mInstalledPackageName = getHelperApkPackageName();
                String instrumentationMethod = getHelperApkInstrumentationMethod();
                if (mInstalledPackageName != null && instrumentationMethod != null) {
                    CLog.i("Executing Helper APK instrumentation: " + instrumentationMethod);
                    try {
                        boolean success =
                                mNativeUi.runHelperApkInstrumentation(
                                        mInstalledPackageName,
                                        "androidx.test.runner.AndroidJUnitRunner",
                                        instrumentationMethod);
                        CLog.i("Helper APK instrumentation status: " + success);
                    } catch (Exception e) {
                        CLog.w("Failed to execute Helper APK instrumentation: " + e.getMessage());
                    }
                }
            } else {
                CLog.w("Helper APK not found in test dependencies: " + configuredApk.getName());
            }
            mHelperApkInstalled = true;
        }
    }

    @After
    public void tearDownUnifiedTestBase() throws Exception {
        if (mSkipSetup) {
            return;
        }
        CLog.i("Tearing down Unified Test Framework...");
        if (mWebUi != null) {
            try {
                CLog.i("Performing post-test browser health verification...");
                mWebUi.verifyNoErrorOverlays();
            } catch (Exception e) {
                CLog.e("Browser health verification failed post-test: " + e.getMessage());
            }
        }
        try {
            if (mDriver != null) {
                try {
                    mDriver.quit();
                } catch (Exception e) {
                    CLog.e("Error quitting WebDriver: " + e.getMessage());
                }
            }
        } finally {
            try {
                if (mService != null && mService.isRunning()) {
                    try {
                        mService.stop();
                    } catch (Exception e) {
                        CLog.e("Error stopping ChromeDriverService: " + e.getMessage());
                    }
                }
            } finally {
                try {
                    ITestDevice device = getDevice();
                    if (device != null && mInstalledPackageName != null) {
                        CLog.i("Uninstalling Helper APK package: " + mInstalledPackageName);
                        try {
                            device.uninstallPackage(mInstalledPackageName);
                        } catch (Exception e) {
                            CLog.e("Error uninstalling Helper APK package: " + e.getMessage());
                        }
                    }
                } finally {
                    if (mChromeDriverResource != null) {
                        mChromeDriverResource.close();
                    }
                    mChromeDriverResource = null;
                    mDriver = null;
                    mService = null;
                    mWebUi = null;
                    mNativeUi = null;
                    mHelperApk = null;
                    mInstalledPackageName = null;
                    mHelperApkInstalled = false;
                }
            }
        }
    }

    public WebDriver getDriver() {
        return mDriver;
    }

    /**
     * Gets the WebUiHelper instance for web automation.
     *
     * @return the WebUiHelper instance
     */
    public WebUiHelper webUi() {
        return mWebUi;
    }

    /**
     * Gets the NativeUiHelper instance for native UI automation.
     *
     * @return the NativeUiHelper instance
     */
    public NativeUiHelper nativeUi() {
        return mNativeUi;
    }

    protected File getHelperApk() {
        return null;
    }

    protected String getHelperApkPackageName() {
        return null;
    }

    protected String getHelperApkInstrumentationMethod() {
        return null;
    }

    /**
     * Checks whether the connected device is a desktop, PC, tablet, or large-screen device.
     *
     * @param device the test device
     * @return true if the device has desktop/tablet characteristics or large screen dimensions
     */
    public static boolean isDesktopDevice(ITestDevice device) {
        if (device == null) {
            return false;
        }
        try {
            String characteristics = device.getProperty("ro.build.characteristics");
            if (characteristics != null) {
                for (String charac : characteristics.split(",")) {
                    String trimmed = charac.trim().toLowerCase(Locale.ROOT);
                    if ("desktop".equals(trimmed)
                            || "pc".equals(trimmed)
                            || "tablet".equals(trimmed)
                            || "chromebook".equals(trimmed)) {
                        return true;
                    }
                }
            }
            String freeform =
                    device.executeShellCommand(
                            "pm has-feature android.software.freeform_window_management");
            if (freeform != null && freeform.trim().equals("true")) {
                return true;
            }
            String pcFeature =
                    device.executeShellCommand("pm has-feature android.hardware.type.pc");
            if (pcFeature != null && pcFeature.trim().equals("true")) {
                return true;
            }
            String sizeOut = device.executeShellCommand("wm size");
            String densityOut = device.executeShellCommand("wm density");
            if (sizeOut != null && densityOut != null) {
                int density = parseDensity(densityOut);
                int[] dimensions = parseDimensions(sizeOut);
                if (density > 0 && dimensions != null && dimensions.length == 2) {
                    int minDimension = Math.min(dimensions[0], dimensions[1]);
                    int swDp = (minDimension * 160) / density;
                    if (swDp >= 600) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            CLog.w("Failed to query device characteristics: " + e.getMessage());
        }
        return false;
    }

    private static int parseDensity(String densityOutput) {
        Matcher m =
                Pattern.compile("(?:Physical|Override) density:\\s*(\\d+)").matcher(densityOutput);
        int density = 0;
        while (m.find()) {
            density = Integer.parseInt(m.group(1));
        }
        return density;
    }

    private static int[] parseDimensions(String sizeOutput) {
        Matcher m =
                Pattern.compile("(?:Physical|Override) size:\\s*(\\d+)x(\\d+)").matcher(sizeOutput);
        int[] dims = null;
        while (m.find()) {
            dims = new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        }
        return dims;
    }

    /**
     * Returns whether the test environment is running on a desktop/tablet device.
     *
     * @return true if desktop device, false if mobile/phone device
     */
    public boolean isDesktopDevice() {
        return isDesktopDevice(getDevice());
    }

    /**
     * Hook to customize or add additional Chrome command-line arguments.
     *
     * @param device the test device
     * @return list of additional command-line arguments to pass to Chrome
     */
    protected List<String> getAdditionalChromeArguments(ITestDevice device) {
        return Collections.emptyList();
    }

    /**
     * Hook to customize the ChromeOptions before WebDriver initialization.
     *
     * @param device the test device
     * @param options the base ChromeOptions instance
     * @return customized ChromeOptions instance
     */
    protected ChromeOptions configureChromeOptions(ITestDevice device, ChromeOptions options) {
        return options;
    }
}
