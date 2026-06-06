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

package com.android.layoutlib.bridge.android;

import android.content.res.Configuration;
import android.os.Looper;
import android.os.Looper_Accessor;
import android.util.DisplayMetrics;
import android.view.BridgeInflater;

import com.android.ide.common.rendering.api.SessionParams;
import com.android.layoutlib.bridge.impl.RenderAction;
import com.android.layoutlib.bridge.impl.RenderActionTestUtil;
import com.android.layoutlib.bridge.intensive.RenderTestBase;
import com.android.layoutlib.bridge.intensive.setup.LayoutLibTestCallback;
import com.android.layoutlib.bridge.intensive.setup.LayoutPullParser;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;

public class PlatformRenderTestCase extends RenderTestBase {
    protected BridgeContext context;
    private BridgeContext oldContext;
    protected BridgeInflater bridgeInflater;

    @BeforeClass
    public static void setUp() {
        Looper.prepareMainLooper();
    }

    @AfterClass
    public static void tearDown() {
        Looper_Accessor.cleanupThread();
    }

    @Before
    public void setUpContext() throws ClassNotFoundException {
        // Setup
        // Create the layout pull parser for our resources (empty.xml can not be part of the test
        // app as it won't compile).
        LayoutPullParser parser = LayoutPullParser.createFromPath("/empty.xml");
        // Create LayoutLibCallback.
        LayoutLibTestCallback layoutLibCallback =
                new LayoutLibTestCallback(getLogger(), mDefaultClassLoader);
        layoutLibCallback.initResources();
        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(layoutLibCallback)
                .setTheme("Theme.Material", false)
                .build();
        DisplayMetrics metrics = new DisplayMetrics();
        Configuration configuration = RenderAction.getConfiguration(params);
        context = new BridgeContext(params.getProjectKey(), metrics, params.getResources(),
                params.getAssets(), params.getLayoutlibCallback(), configuration,
                params.getTargetSdkVersion(), params.isRtlSupported());

        context.initResources(params.getAssets());
        bridgeInflater = new BridgeInflater(context, params.getLayoutlibCallback());
        oldContext = RenderActionTestUtil.setBridgeContext(context);
    }

    @After
    public void recoverContext() {
        RenderActionTestUtil.setBridgeContext(oldContext);
        context.disposeResources();
    }
}
