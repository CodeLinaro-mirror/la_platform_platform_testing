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

import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import java.util.regex.Pattern;

public class BrowserUiUtils {

    /**
     * Safely clicks on an object matched by the selector, waiting up to the timeout.
     *
     * @param device the UiDevice instance
     * @param selector the selector to find the object
     * @param timeout the timeout in milliseconds
     * @return true if the object was found and clicked, false otherwise
     */
    public static boolean safeClickBySelector(UiDevice device, BySelector selector, long timeout) {
        UiObject2 object = device.wait(Until.findObject(selector), timeout);
        if (object != null) {
            object.click();
            return true;
        }
        return false;
    }

    /**
     * Safely clicks on an object matched by text or content description, waiting up to the timeout.
     *
     * @param device the UiDevice instance
     * @param value the text or description to match
     * @param timeout the timeout in milliseconds
     * @return true if the object was found and clicked, false otherwise
     */
    public static boolean safeClickByTextOrDesc(UiDevice device, String value, long timeout) {
        Pattern pattern = Pattern.compile(value);
        UiObject2 object =
                device.wait(
                        d -> {
                            UiObject2 objectText = d.findObject(By.text(pattern));
                            return objectText != null ? objectText : d.findObject(By.desc(pattern));
                        },
                        timeout);
        if (object != null) {
            object.click();
            return true;
        }
        return false;
    }

    /**
     * Waits until the object matched by text or content description is gone.
     *
     * @param device the UiDevice instance
     * @param value the text or description to match
     * @param timeout the timeout in milliseconds
     * @return true if the object is gone within the timeout, false otherwise
     */
    public static boolean waitUntilTextAndDescGone(UiDevice device, String value, long timeout) {
        Pattern pattern = Pattern.compile(value);
        return device.wait(Until.gone(By.text(pattern)), timeout)
                && device.wait(Until.gone(By.desc(pattern)), timeout);
    }

    /**
     * Validates that an object matched by text or content description is present, waiting up to the
     * timeout.
     *
     * @param device the UiDevice instance
     * @param value the text or description to match
     * @param timeout the timeout in milliseconds
     * @return true if the object is present, false otherwise
     */
    public static boolean validateUiByTextOrDesc(UiDevice device, String value, long timeout) {
        Pattern pattern = Pattern.compile(value);
        return device.wait(
                d -> d.hasObject(By.text(pattern)) || d.hasObject(By.desc(pattern)), timeout);
    }

    /**
     * Validates if an object matched by text or content description is present immediately.
     *
     * @param device the UiDevice instance
     * @param value the text or description to match
     * @return true if the object is present, false otherwise
     */
    public static boolean validateUiByTextOrDesc(UiDevice device, String value) {
        Pattern pattern = Pattern.compile(value);
        return device.hasObject(By.text(pattern)) || device.hasObject(By.desc(pattern));
    }
}
