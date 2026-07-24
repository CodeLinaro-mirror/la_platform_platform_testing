/*
 * Copyright (C) 2023 The Android Open Source Project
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

package android.platform.tests;

import static junit.framework.Assert.assertFalse;
import static junit.framework.Assert.assertTrue;

import android.content.Context;
import android.os.SystemClock;
import android.platform.helpers.HelperAccessor;
import android.platform.helpers.IAutoHomeHelper;
import android.platform.helpers.IAutoStatusBarHelper;
import android.util.Log;

import androidx.test.InstrumentationRegistry;
import androidx.test.runner.AndroidJUnit4;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.Direction;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.regex.Pattern;

@RunWith(AndroidJUnit4.class)
public class BrightnessPaletteTest {

    private HelperAccessor<IAutoHomeHelper> mHomeHelper;
    private HelperAccessor<IAutoStatusBarHelper> mStatusBarHelper;
    private UiDevice mDevice;
    private static final String LOG_TAG = BrightnessPaletteTest.class.getSimpleName();

    public BrightnessPaletteTest() {
        mHomeHelper = new HelperAccessor<>(IAutoHomeHelper.class);
        mStatusBarHelper = new HelperAccessor<>(IAutoStatusBarHelper.class);
        mDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    }

    @Before
    public void openBrightnessPalette() {
        Log.i(LOG_TAG, "Act: Dismiss HUN if present");
        dismissHunIfPresent();
        Log.i(LOG_TAG, "Act: Brightness palette is open");
        mHomeHelper.get().openBrightnessPalette();

        int retries = 5;
        while (retries > 0 && !mHomeHelper.get().hasDisplayBrightessPalette()) {
            Log.i(LOG_TAG, "Waiting for brightness palette to open... (retries=" + retries + ")");
            SystemClock.sleep(500);
            retries--;
        }
    }

    private boolean isHunOnBottom() {
        try {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            Context systemUiContext = context.createPackageContext("com.android.systemui", 0);
            int resId =
                    systemUiContext
                            .getResources()
                            .getIdentifier(
                                    "config_showHeadsUpNotificationOnBottom",
                                    "bool",
                                    "com.android.systemui");
            if (resId != 0) {
                return systemUiContext.getResources().getBoolean(resId);
            } else {
                Log.w(
                        LOG_TAG,
                        "config_showHeadsUpNotificationOnBottom resource not found in SystemUI");
            }
        } catch (Exception e) {
            Log.e(LOG_TAG, "Error reading config_showHeadsUpNotificationOnBottom", e);
        }
        return false; // Default to false (top)
    }

    private void dismissHunIfPresent() {
        UiObject2 hun = mDevice.findObject(By.res(Pattern.compile(".*:id/notification_headsup")));
        if (hun != null) {
            boolean onBottom = isHunOnBottom();
            Direction direction = onBottom ? Direction.DOWN : Direction.UP;
            Log.i(
                    LOG_TAG,
                    "HUN present (onBottom=" + onBottom + "), dismissing with swipe " + direction);
            hun.swipe(direction, 1.0f);
        } else {
            Log.i(LOG_TAG, "No HUN present");
        }
    }





    @Test
    public void testBrightnessPaletteIsDisplayed() {
        Log.i(LOG_TAG, "Assert: Brightness palette is open");
        assertTrue(
                "Brightness palette did not open", mHomeHelper.get().hasDisplayBrightessPalette());
    }

    @Test
    public void testAdaptiveBrightnessSettingIsDisplayed() {
        Log.i(LOG_TAG, "Assert: Adaptive brightness is open");
        assertTrue("Adaptive brightness did not open", mHomeHelper.get().hasAdaptiveBrightness());
    }

    @Test
    public void testAdaptiveBrightnessToggleSwitch() {
        Log.i(LOG_TAG, "Assert: Default Adaptive brightness is OFF");
        assertFalse(
                "Adaptive brightness toggle switch in ON ",
                mStatusBarHelper.get().isAdaptiveBrightnessOn());
        Log.i(LOG_TAG, "Act: Turn On Adaptive Brightness Toggle Switch");
        mStatusBarHelper.get().clickOnAdaptiveBrightnessToggleSwitch();
        Log.i(LOG_TAG, "Assert: Default Adaptive brightness is ON");
        assertTrue(
                "Adaptive brightness toggle switch in OFF",
                mStatusBarHelper.get().isAdaptiveBrightnessOn());
        Log.i(LOG_TAG, "Act: Turn Off Adaptive Brightness Toggle Switch");
        mStatusBarHelper.get().clickOnAdaptiveBrightnessToggleSwitch();
        Log.i(LOG_TAG, "Assert: Default Adaptive brightness is OFF");
        assertFalse(
                "Adaptive brightness toggle switch in ON ",
                mStatusBarHelper.get().isAdaptiveBrightnessOn());
    }

    @After
    public void goToHomeScreen() {
        mHomeHelper.get().open();
    }
}
