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

package android.platform.test.rule;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.util.Log;
import androidx.test.platform.app.InstrumentationRegistry;

/**
 * Utility class to dynamically resolve localized application labels using the package manager.
 */
public class AppLabelUtils {
    private static final String LOG_TAG = "AppLabelUtils";

    private final Context mContext;

    public AppLabelUtils() {
        this(InstrumentationRegistry.getInstrumentation().getTargetContext());
    }

    public AppLabelUtils(Context context) {
        mContext = context;
    }

    /**
     * Returns the dynamically resolved localized application label for the given package name.
     * Falls back to the provided default English name if the package cannot be resolved.
     */
    public String getLocalizedAppLabel(String packageName, String defaultEnglishName) {
        try {
            PackageManager pm = mContext.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (label != null) {
                return label.toString();
            }
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(LOG_TAG, "Package " + packageName + " not found. Using fallback label: " + defaultEnglishName, e);
        } catch (Exception e) {
            Log.e(LOG_TAG, "Error resolving label for " + packageName, e);
        }
        return defaultEnglishName;
    }
}
