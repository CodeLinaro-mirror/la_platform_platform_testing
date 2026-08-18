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

package com.android.testing.unified.sample;

import com.android.testing.unified.UnifiedTestWorkflow;
import com.android.tradefed.testtype.DeviceJUnit4ClassRunner;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.File;
import java.time.Duration;
import java.util.Collections;

@RunWith(DeviceJUnit4ClassRunner.class)
public class SampleUnifiedTest extends UnifiedTestWorkflow {

    @Override
    protected File getHelperApk() {
        return new File("UnifiedSampleHelperApp.apk");
    }

    @Override
    protected String getHelperApkPackageName() {
        return "com.android.testing.unified.sample.helper";
    }

    @Override
    protected String getHelperApkInstrumentationMethod() {
        return getHelperApkPackageName() + ".BrowserPromoDismissHelper#dismissBrowserPromos";
    }

    private void waitForWebRtcStreamLive(WebElement videoElement) {
        webUi().verifyNoErrorOverlays();
        new WebDriverWait(getDriver(), Duration.ofSeconds(30))
                .until(
                        webDriver -> {
                            Boolean isLive =
                                    (Boolean)
                                            webUi().executeJavascript(
                                                            "const v = arguments[0];"
                                                                    + " if (!v) return false;"
                                                                    + " if (v.currentTime > 0)"
                                                                    + " return true;"
                                                                    + " const s = v.srcObject;"
                                                                    + " return s"
                                                                    + " && s.getVideoTracks"
                                                                    + " && s.getVideoTracks()[0]"
                                                                    + " && s.getVideoTracks()[0]"
                                                                    + ".readyState === 'live';",
                                                            videoElement);
                            return Boolean.TRUE.equals(isLive);
                        });
    }

    @Test
    public void testWebRtcCameraCaptureWorkflow() throws Exception {
        Assert.assertNotNull("WebDriver should be initialized", getDriver());
        Assert.assertNotNull("WebUiHelper should be initialized", webUi());
        Assert.assertNotNull("NativeUiHelper should be initialized", nativeUi());

        // 1. Navigate to official WebRTC getUserMedia (Camera) sample page
        webUi().navigateTo("https://webrtc.github.io/samples/src/content/getusermedia/gum/");
        webUi().waitForElementVisible(By.id("container"));
        webUi().dismissCookieConsentBanners();

        // 2. Find and click the Open camera button
        WebElement showVideoButton = webUi().waitForElementVisible(By.id("showVideo"));
        Assert.assertNotNull("Show video button should be present", showVideoButton);
        webUi().executeJavascript(
                        "arguments[0].scrollIntoView({block: 'center'});", showVideoButton);

        // Perform physical touch click over CDP to satisfy W3C transient user activation
        // requirement on mobile viewports
        PointerInput touch = new PointerInput(PointerInput.Kind.TOUCH, "touch");
        Sequence tap = new Sequence(touch, 0);
        tap.addAction(
                touch.createPointerMove(
                        Duration.ZERO, PointerInput.Origin.fromElement(showVideoButton), 0, 0));
        tap.addAction(touch.createPointerDown(PointerInput.MouseButton.LEFT.asArg()));
        tap.addAction(touch.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));
        ((org.openqa.selenium.remote.RemoteWebDriver) getDriver())
                .perform(Collections.singletonList(tap));
        webUi().executeJavascript("arguments[0].click();", showVideoButton);

        // 3. Execute UIAutomator instrumentation to interact with Android system Camera permission
        // dialog
        boolean success =
                nativeUi()
                        .runHelperApkInstrumentation(
                                getHelperApkPackageName(),
                                "androidx.test.runner.AndroidJUnitRunner",
                                "com.android.testing.unified.sample.helper"
                                        + ".SampleUiAutomatorHelper#acceptCameraPermission");
        Assert.assertTrue("Instrumentation should complete successfully", success);

        // 4. Verify that the video element successfully receives and plays the captured camera
        // stream
        WebElement videoElement = webUi().waitForElementVisible(By.id("gum-local"));
        Assert.assertNotNull("Video element should be visible", videoElement);
        webUi().executeJavascript(
                        "const v = arguments[0]; if (v) { v.muted = true; v.play().catch(e => {});"
                                + " }",
                        videoElement);

        waitForWebRtcStreamLive(videoElement);
    }
}
