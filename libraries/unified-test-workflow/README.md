# Unified Test Workflow (`unified-test-workflow`)

The **Unified Test Workflow** is a Trade Federation (Tradefed) host-side library that enables test developers to seamlessly orchestrate and interleave both **Native Android UI automation** (via ADB/UIAutomator) and **Advanced Web/Browser automation** (via Selenium WebDriver and Chrome DevTools Protocol / CDP) within a single test execution lifecycle.

## 1. Architecture & Philosophy

In traditional Android Power and Performance (PnP) testing, workloads were strictly separated into either on-device instrumentation tests (for native apps) or host-driven WebDriver wrappers (like Crossbench) for web browser evaluation.

`unified-test-workflow` eliminates this boundary by running as a Tradefed host-driven test (`@RunWith(DeviceJUnit4ClassRunner.class)`). It provides full access to the underlying device (`ITestDevice`) while dynamically provisioning and managing a local `ChromeDriverService` and Selenium `WebDriver` session connected directly to the on-device Chrome browser.

```
+-------------------------------------------------------------------+
|                     Tradefed Host Test Runner                     |
|               (extends UnifiedTestWorkflow)                       |
+---------------------------------+---------------------------------+
                                  |
        +-------------------------+-------------------------+
        |                                                   |
        v (ADB / am instrument)                             v (WebDriver / CDP Protocol)
+-------------------------------+           +-------------------------------+
|       Android DUT Device      |           |    On-Device Chrome Browser   |
|  (Native App / Helper APK)    |           | (com.android.chrome / Web UI) |
+-------------------------------+           +-------------------------------+
```

---

## 2. Base Class Lifecycle (`UnifiedTestWorkflow`)

To consume the framework, test classes simply extend `UnifiedTestWorkflow` and annotate with `@RunWith(DeviceJUnit4ClassRunner.class)`.

### `@Before` Setup Lifecycle
When a test begins, the base class automatically performs the following operations:
1. **Device Verification:** Ensures `ITestDevice` is connected and accessible.
2. **Helper APK Provisioning:** If `getHelperApk()` is overridden and provides a valid APK file, it is automatically installed onto the device.
3. **Native UI Helper Initialization:** Instantiates `NativeUiHelper` wrapping the device session.
4. **Dynamic ChromeDriver Provisioning:** Detects the installed version of `com.android.chrome` on the DUT, downloads the matching `ChromeDriver` binary from official repositories, and launches a local host `ChromeDriverService`.
5. **WebDriver & CDP Connection:** Initializes a `ChromeDriver` session configured via `ChromeOptions` to target the DUT serial and Android Chrome package, exposing `WebUiHelper`.

### `@After` Teardown Lifecycle
Upon test completion (or failure), the framework cleans up gracefully:
1. **Terminates WebDriver Session:** Calls `driver.quit()`.
2. **Shuts Down ChromeDriverService:** Stops the host daemon process.
3. **Uninstalls Helper APK:** If `getHelperApkPackageName()` is overridden, uninstalls the temporary helper package from the DUT.

---

<!-- common_typos_disable -->

## 3. Helper APIs

### `WebUiHelper` (`webUi()`)
Exposes robust, fluent utilities for interacting with web pages, handling explicit synchronization waits, and sending direct CDP commands or JavaScript.

- `navigateTo(String url)`: Navigates the on-device browser to a target URL.
- `waitForElementVisible(By locator)` / `waitForElementClickable(By locator)`: Built-in explicit waits (default 15s) to handle web element rendering and flakiness.
- `clickElement(By locator)` / `sendKeys(By locator, CharSequence... keys)`: Synchronized element interactions.
- `executeJavascript(String script, Object... args)`: Executes arbitrary JavaScript within the current browser context.
- `sendCdpCommand(String command, Map<String, Object> parameters)`: Directly issues Chrome DevTools Protocol commands (e.g., network throttling, emulation, or performance profiling).

### `NativeUiHelper` (`nativeUi()`)
Provides host-side wrappers for driving native OS interactions and app workflows via ADB shell commands and instrumentation.

- `launchApp(String packageName)`: Synchronously launches an Android package on the DUT via `am start -W -S`.
- `click(int x, int y)` / `swipe(int startX, int startY, int endX, int endY, int durationMs)`: Direct input injection for tap and swipe events.
- `executeShellCommand(String command)`: Executes raw ADB shell commands on the device.
- `runHelperApkInstrumentation(String packageName, String runner, String testClassOrArgs)`: Executes custom UIAutomator test helper instrumentation on the device via `RemoteAndroidTestRunner`.

---

## 4. Overriding Helper APK Installation (Sample Implementation)

For advanced native automation requiring custom UIAutomator logic, test developers can provide an on-device helper APK. By overriding protected methods in `UnifiedTestWorkflow`, the framework automatically manages the installation, setup instrumentation, and teardown of the helper APK across the test lifecycle.

Additionally, test cases can toggle `mSkipSetup = true;` to skip framework setup when required.

Below is the canonical reference implementation from `platform_testing/tests/unified-test-sample/`:

```java
package com.android.testing.unified.sample;

import com.android.testing.unified.UnifiedTestWorkflow;
import com.android.tradefed.testtype.DeviceJUnit4ClassRunner;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openqa.selenium.By;

@RunWith(DeviceJUnit4ClassRunner.class)
public class SampleUnifiedTest extends UnifiedTestWorkflow {

    @Override
    protected File getHelperApk() {
        // Resolved automatically by Tradefed's data dependencies
        return new File("UnifiedSampleHelperApp.apk");
    }

    @Override
    protected String getHelperApkPackageName() {
        // Target helper package name for automated teardown uninstall
        return "com.android.testing.unified.sample.helper";
    }

    @Override
    protected String getHelperApkInstrumentationMethod() {
        // Method invoked automatically upon helper installation during setup
        return getHelperApkPackageName() + ".BrowserPromoDismissHelper#dismissBrowserPromos";
    }

    @Test
    public void testWebRtcCameraCaptureWorkflow() throws Exception {
        // 1. Web UI: WebDriver navigation and WebRTC camera stream testing
        webUi().navigateTo("https://webrtc.github.io/samples/src/content/getusermedia/gum/");
        webUi().waitForElementVisible(By.id("container"));
        webUi().executeJavascript("console.log('Executed JS in Chrome');");

        // 2. Helper APK: On-device UIAutomator instrumentation execution
        nativeUi().runHelperApkInstrumentation(
            getHelperApkPackageName(),
            "androidx.test.runner.AndroidJUnitRunner",
            getHelperApkPackageName() + ".SampleUiAutomatorHelper#acceptCameraPermission"
        );
    }
}
```
