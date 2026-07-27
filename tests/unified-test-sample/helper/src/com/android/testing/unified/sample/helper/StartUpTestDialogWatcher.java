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

import android.app.Instrumentation;

import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.UiWatcher;

import java.util.Arrays;
import java.util.List;

public class StartUpTestDialogWatcher implements UiWatcher {

    private static final String CLOSE_BUTTON = "Close";
    private static final String GOT_IT = "Got it";
    private static final String NO_THANKS = "drive-mobile-promo-close";
    private static final String STAY_IN_APP = "Stay in app";
    private static final String ACCEPT_CONTINUE = "Accept & continue";
    private static final String NO_THANKS_TEXT = "No thanks";
    private static final String ALLOW = "Allow";
    private static final long MIN_TIMEOUT_MS = 1000;
    private List<String> mDialogButtonList =
            Arrays.asList(
                    CLOSE_BUTTON,
                    GOT_IT,
                    NO_THANKS,
                    STAY_IN_APP,
                    ACCEPT_CONTINUE,
                    NO_THANKS_TEXT,
                    ALLOW);
    private final UiDevice mDevice;

    public StartUpTestDialogWatcher(Instrumentation instrumentation) {
        mDevice = UiDevice.getInstance(instrumentation);
    }

    @Override
    public boolean checkForCondition() {
        for (String dialogButton : mDialogButtonList) {
            if (BrowserUiUtils.validateUiByTextOrDesc(mDevice, dialogButton)) {
                return BrowserUiUtils.safeClickByTextOrDesc(mDevice, dialogButton, MIN_TIMEOUT_MS);
            }
            BySelector selector = By.res(dialogButton);
            if (mDevice.hasObject(selector)) {
                UiObject2 button = mDevice.findObject(selector);
                button.click();
                return true;
            }
        }
        return false;
    }
}
