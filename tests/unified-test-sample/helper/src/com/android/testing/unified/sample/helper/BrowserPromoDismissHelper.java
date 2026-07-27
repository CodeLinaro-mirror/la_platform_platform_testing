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

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.regex.Pattern;

@RunWith(AndroidJUnit4.class)
public class BrowserPromoDismissHelper {

    @Test
    public void dismissBrowserPromos() throws Exception {
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());

        // Combined pattern for known Chrome promo resource IDs and the drive promo close button
        Pattern resPattern =
                Pattern.compile(
                        "com.android.chrome:id/(account_picker_continue_as_button|button_secondary"
                            + "|signin_fre_continue_button|signin_fre_dismiss_button|ack_button"
                            + "|negative_button|positive_button)|.*:id/drive-mobile-promo-close");

        // Combined pattern for common promo button texts
        Pattern textPattern =
                Pattern.compile(
                        "Close|Got it|Stay in app|Accept & continue|No thanks|Allow",
                        Pattern.CASE_INSENSITIVE);

        System.out.println("BrowserPromoDismissHelper: scanning for FRE/promo dialogs");

        // Loop to handle chains of promos (e.g. click one, wait for next).
        // We limit to 3 passes, each pass waits up to 2 seconds for a promo to appear.
        for (int pass = 0; pass < 3; pass++) {
            final int currentPass = pass;

            UiObject2 promoButton =
                    device.wait(
                            d -> {
                                // 1. Check by resource ID
                                UiObject2 obj = d.findObject(By.res(resPattern));
                                if (obj != null && obj.isEnabled()) {
                                    return obj;
                                }
                                // 2. Check by text
                                obj = d.findObject(By.text(textPattern));
                                if (obj != null && obj.isEnabled()) {
                                    return obj;
                                }
                                // 3. Check by desc
                                obj = d.findObject(By.desc(textPattern));
                                if (obj != null && obj.isEnabled()) {
                                    return obj;
                                }
                                return null;
                            },
                            2000 // Timeout: 2 seconds
                            );

            if (promoButton != null) {
                String text = promoButton.getText();
                String res = promoButton.getResourceName();
                System.out.println(
                        "BrowserPromoDismissHelper: clicking promo button (pass "
                                + currentPass
                                + "): "
                                + (text != null ? text : "")
                                + " ["
                                + (res != null ? res : "")
                                + "]");
                promoButton.click();
                device.waitForIdle(1000);
            } else {
                // No promo found within the timeout, we can safely stop scanning
                System.out.println(
                        "BrowserPromoDismissHelper: no promo found (pass " + currentPass + ")");
                break;
            }
        }
    }
}
