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

package android.platform.test.rule;

import android.util.Log;

import com.android.launcher3.tapl.LauncherInstrumentation;
import com.android.launcher3.tapl.Workspace;

import org.junit.runner.Description;

/** Drags an app to the homescreen for quick access. */
public class AddAppToHomescreenRule extends TestWatcher {
    private static final String LOG_TAG = AddAppToHomescreenRule.class.getSimpleName();
    private static final String ADD_APP_TO_HOMESCREEN = "add-app-to-homescreen";
    private static final String HOME_SCREEN_APP_NAME = "homescreen-app-name";

    private final LauncherInstrumentation mLauncher = new LauncherInstrumentation();

    private String mAppName;
    private String mPackageName;
    private boolean mIsAppNameResolved = false;

    public AddAppToHomescreenRule() {
    }

    public AddAppToHomescreenRule(String appName) {
        mAppName = appName;
    }

    /**
     * Initializes the rule to add an app by its package name, falling back to a default app name.
     * The localized app name will be dynamically resolved using the package manager.
     */
    public AddAppToHomescreenRule(String packageName, String defaultAppName) {
        mPackageName = packageName;
        mAppName = defaultAppName;
    }

    /** Returns the resolved app name that will be used to find the app in the drawer. */
    public String getAppName() {
        if (mPackageName != null && !mIsAppNameResolved) {
            mAppName = new AppLabelUtils().getLocalizedAppLabel(mPackageName, mAppName);
            mIsAppNameResolved = true; // Resolve only once
        }
        if (mAppName == null) {
            throw new IllegalStateException("App name could not be resolved and no default was provided.");
        }
        return mAppName;
    }

    @Override
    protected void starting(Description description) {
        if (!Boolean.parseBoolean(getArguments().getString(ADD_APP_TO_HOMESCREEN, "true"))) {
            Log.d(LOG_TAG, "Adding the app icon to the homescreen is disabled.");
            return;
        }

        String appNameArg = getArguments().getString(HOME_SCREEN_APP_NAME, "");
        if (appNameArg != null && !appNameArg.isEmpty()) {
           mAppName = appNameArg;
           mIsAppNameResolved = true; // Discard dynamic resolution if overridden by arguments
        }

        String appName = getAppName();

        // TODO(b/241957916): Use the #goHome method when it's synced to AOSP.
        mLauncher.pressHome();
        Workspace workspace = mLauncher.getWorkspace();
        if (workspace.tryGetWorkspaceAppIcon(appName) != null) {
            Log.d(LOG_TAG, String.format("App icon (%s) is already on the homescreen.", appName));
        } else {
            Log.d(LOG_TAG, String.format("Adding app icon (%s) to the homescreen.", appName));
            workspace
                    .switchToAllApps()
                    .getAppIcon(appName)
                    .dragToWorkspace(/* startsActivity */ false, /* isWidgetShortcut */ false);
        }
    }
}
