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

package com.android.testing.unified.sample.helper;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.regex.Pattern;

@RunWith(AndroidJUnit4.class)
public class SampleUiAutomatorHelper {

    @Test
    public void performNativeInteraction() throws Exception {
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        device.pressHome();

        UiObject2 app = device.wait(Until.findObject(By.descContains("Chrome")), 3000);
        if (app != null) {
            app.click();
            device.waitForIdle();
        }
    }

    @Test
    public void acceptCameraPermission() throws Exception {
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        System.out.println(
                "SampleUiAutomatorHelper: Checking for system Camera permission dialogs...");

        Pattern pattern =
                Pattern.compile(
                        "(?i).*\\b(While using the app|Allow|Only this time|OK|Accept"
                                + "|Start now)\\b.*");
        UiObject2 button = device.wait(Until.findObject(By.text(pattern)), 500);
        if (button == null) {
            button = device.wait(Until.findObject(By.desc(pattern)), 300);
        }

        if (button != null && button.isEnabled()) {
            System.out.println(
                    "SampleUiAutomatorHelper: Clicked permission button: " + button.getText());
            button.click();
            device.waitForIdle();
        } else {
            System.out.println(
                    "SampleUiAutomatorHelper: No permission dialog detected or clicked.");
        }
    }
}
