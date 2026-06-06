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

package android.platform.systemui_tapl.controller;

import android.content.Context;
import android.platform.helpers.ShadeUtils;
import android.platform.systemui_tapl.ui.Root;
import android.view.Display;

/** Controller for retrieving shade state and controlling it. */
public class ShadeController {

    private final int mDisplayId;

    private ShadeController(int displayId) {
        mDisplayId = displayId;
    }

    public static ShadeController get() {
        return get(Display.DEFAULT_DISPLAY);
    }

    public static ShadeController get(int displayId) {
        return new ShadeController(displayId);
    }

    /**
     * Checks the state of the split shade.
     *
     * @return true if the shade is split.
     */
    public boolean isSplitShade() {
        Context context = Root.get(mDisplayId).getDisplayContext();
        return ShadeUtils.isSplitShadeConfig(context);
    }
}
