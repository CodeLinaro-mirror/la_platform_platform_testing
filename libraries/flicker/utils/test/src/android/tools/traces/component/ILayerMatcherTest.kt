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

package android.tools.traces.component

import android.graphics.Color
import android.graphics.RectF
import android.graphics.Region
import android.tools.Cache
import android.tools.datatypes.ActiveBuffer
import android.tools.datatypes.defaultColor
import android.tools.traces.surfaceflinger.CornerRadii
import android.tools.traces.surfaceflinger.HwcCompositionType
import android.tools.traces.surfaceflinger.Layer
import android.tools.traces.surfaceflinger.Transform
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** To run this test: `atest FlickerLibUtilsTest:ILayerMatcherTest` */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ILayerMatcherTest {

    @Before
    fun before() {
        Cache.clear()
    }

    @Test
    fun testFilterLayers() {
        val matcher1 = ComponentNameMatcher("com.example", "com.example.Activity1")
        val layer1 = makeLayer(name = "com.example/com.example.Activity1#0", id = 1)
        val layer2 = makeLayer(name = "com.other/com.other.Activity2#0", id = 2)

        val matched = matcher1.filterLayers(listOf(layer1, layer2))
        assertThat(matched).containsExactly(layer1)
    }

    @Test
    fun testOrLayerMatcher() {
        val matcher1 = ComponentNameMatcher("com.example", "com.example.Activity1") as ILayerMatcher
        val matcher2 = ComponentNameMatcher("com.other", "com.other.Activity2") as ILayerMatcher
        val orMatcher = matcher1.or(matcher2)

        val layer1 = makeLayer(name = "com.example/com.example.Activity1#0", id = 1)
        val layer2 = makeLayer(name = "com.other/com.other.Activity2#0", id = 2)
        val layer3 = makeLayer(name = "com.unrelated/com.unrelated.Activity3#0", id = 3)

        assertThat(orMatcher.layerMatchesAnyOf(layer1)).isTrue()
        assertThat(orMatcher.layerMatchesAnyOf(layer2)).isTrue()
        assertThat(orMatcher.layerMatchesAnyOf(layer3)).isFalse()

        assertThat(orMatcher.toLayerIdentifier())
            .isEqualTo("com.example/com.example.Activity1# or com.other/com.other.Activity2#")
    }

    @Test
    fun testComponentSplashScreenMatcher() {
        val baseMatcher = ComponentNameMatcher("com.example", "com.example.Activity1")
        val splashMatcher = ComponentSplashScreenMatcher(baseMatcher)

        // Construct splash screen hierarchy: grandparent (matching activity) -> parent -> splash screen layer
        val grandparent = makeLayer(name = "ActivityRecord{com.example/.Activity1}", id = 1)
        val parent = makeLayer(name = "ContainerLayer", id = 2, parent = grandparent)
        val splashLayer = makeLayer(name = "Splash Screen com.example#0", id = 3, parent = parent)
        parent.addChild(splashLayer)
        grandparent.addChild(parent)

        assertThat(splashMatcher.layerMatchesAnyOf(splashLayer)).isTrue()
        assertThat(splashMatcher.layerMatchesAnyOf(parent)).isFalse()
        assertThat(splashMatcher.layerMatchesAnyOf(grandparent)).isFalse()
    }

    @Test
    fun testSurfaceViewBackgroundMatcher() {
        val bgMatcher = SurfaceViewBackgroundMatcher()

        val bgLayer1 = makeLayer(name = "Background for SurfaceView#0", id = 1)
        val bgLayer2 = makeLayer(name = "Background for com.example.MainActivity SurfaceView#0", id = 2)
        val normalLayer = makeLayer(name = "com.example/com.example.MainActivity#0", id = 3)

        assertThat(bgMatcher.layerMatchesAnyOf(bgLayer1)).isTrue()
        assertThat(bgMatcher.layerMatchesAnyOf(bgLayer2)).isTrue()
        assertThat(bgMatcher.layerMatchesAnyOf(normalLayer)).isFalse()
    }

    private fun makeLayer(
        name: String = "",
        id: Int = 0,
        parent: Layer? = null,
    ): Layer {
        val layer = Layer.from(
            name = name,
            id = id,
            parentId = parent?.id ?: 0,
            z = 0,
            visibleRegion = Region(),
            activeBuffer = ActiveBuffer.EMPTY,
            flags = 0,
            bounds = RectF(),
            color = defaultColor(),
            shadowRadius = -1f,
            cornerRadii = CornerRadii.EMPTY,
            effectiveCornerRadii = CornerRadii.EMPTY,
            screenBounds = RectF(),
            transform = Transform.EMPTY,
            currFrame = -1,
            effectiveScalingMode = -1,
            bufferTransform = Transform.EMPTY,
            hwcCompositionType = HwcCompositionType.HWC_TYPE_UNSPECIFIED,
            backgroundBlurRadius = -1,
            crop = null,
            isRelativeOf = false,
            zOrderRelativeOfId = -1,
            stackId = -1,
        )
        layer.parent = parent
        return layer
    }
}
