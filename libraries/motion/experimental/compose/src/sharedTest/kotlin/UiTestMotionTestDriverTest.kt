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

@file:OptIn(ExperimentalTestApi::class)

package platform.test.motion.experimental.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import platform.test.motion.experimental.timeseries.FeatureKey

@RunWith(AndroidJUnit4::class)
class UiTestMotionTestDriverTest {

    @Test
    fun createMotionCapture_withComposeUiTest_drivesRecording() = runComposeUiTest {
        val motion = createMotionCapture()
        var size by mutableStateOf(10.dp)

        setContent {
            motion.Root { Box(Modifier.testTag("box").size(size).background(Color.Green)) }
        }

        val sizeKey = FeatureKey<Float>("size")
        val ts =
            motion.record(
                sampling = {
                    onNode(hasTestTag("box")) { feature(sizeKey) { it.size.width.toFloat() } }
                }
            ) {
                awaitFrames(2)
                size = 50.dp
                awaitFrames(2)
            }

        assertThat(ts.frameCount).isEqualTo(4)
        assertThat(ts.dataPoints(sizeKey)).hasSize(4)
    }
}
