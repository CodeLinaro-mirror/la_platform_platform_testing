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

package android.platform.test.rule

import androidx.test.uiautomator.UiDevice
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import com.google.common.truth.Truth.assertThat

/** Unit tests for [SurfaceFlingerRule]. */
class SurfaceFlingerRuleTest {
    private val description = Description.createTestDescription("class", "method")
    private val mockUiDevice = mock<UiDevice>()

    private val rule = SurfaceFlingerRule(uiDevice = mockUiDevice)

    @Test
    fun testSetDisplayModeConstraints_rawConstraints() {
        val statement = object : Statement() {
            override fun evaluate() {
                rule.setDisplayModeConstraints("test_constraint=123")
            }
        }

        rule.apply(statement, description).evaluate()

        val inOrder = inOrder(mockUiDevice)
        inOrder.verify(mockUiDevice)
            .executeShellCommand("sfdo debug-mode-constraints test_constraint=123")
        inOrder.verify(mockUiDevice).executeShellCommand("sfdo debug-mode-constraints")
    }

    @Test
    fun testSetDisplayModeConstraints_allDisplays() {
        val statement = object : Statement() {
            override fun evaluate() {
                rule.setDisplayModeConstraints(displays = DisplayTarget.ALL)
            }
        }

        rule.apply(statement, description).evaluate()

        val inOrder = inOrder(mockUiDevice)
        inOrder.verify(mockUiDevice)
            .executeShellCommand("sfdo debug-mode-constraints ")
        inOrder.verify(mockUiDevice).executeShellCommand("sfdo debug-mode-constraints")
    }

    @Test
    fun testSetDisplayModeConstraints_externalDisplay() {
        val statement = object : Statement() {
            override fun evaluate() {
                rule.setDisplayModeConstraints(displays = DisplayTarget.EXTERNAL)
            }
        }

        rule.apply(statement, description).evaluate()

        val inOrder = inOrder(mockUiDevice)
        inOrder.verify(mockUiDevice)
            .executeShellCommand("sfdo debug-mode-constraints displays=external")
        inOrder.verify(mockUiDevice).executeShellCommand("sfdo debug-mode-constraints")
    }

    @Test
    fun testSetDisplayModeConstraints_displayIds() {
        val statement = object : Statement() {
            override fun evaluate() {
                rule.setDisplayModeConstraints(displayIds = listOf(1L, 2L))
            }
        }

        rule.apply(statement, description).evaluate()

        val inOrder = inOrder(mockUiDevice)
        inOrder.verify(mockUiDevice)
            .executeShellCommand("sfdo debug-mode-constraints displays=id1+id2")
        inOrder.verify(mockUiDevice).executeShellCommand("sfdo debug-mode-constraints")
    }

    @Test
    fun testSetDisplayModeConstraints_maxPixelCount() {
        val statement = object : Statement() {
            override fun evaluate() {
                rule.setDisplayModeConstraints(maxPixelCount = 1920L * 1080L)
            }
        }

        rule.apply(statement, description).evaluate()

        val inOrder = inOrder(mockUiDevice)
        inOrder.verify(mockUiDevice)
            .executeShellCommand("sfdo debug-mode-constraints max_pixel_count=2073600")
        inOrder.verify(mockUiDevice).executeShellCommand("sfdo debug-mode-constraints")
    }

    @Test
    fun testSetDisplayModeConstraints_externalAndMaxPixelCount() {
        val statement = object : Statement() {
            override fun evaluate() {
                rule.setDisplayModeConstraints(
                    displays = DisplayTarget.EXTERNAL,
                    maxPixelCount = 100L
                )
            }
        }

        rule.apply(statement, description).evaluate()

        val inOrder = inOrder(mockUiDevice)
        inOrder.verify(mockUiDevice)
            .executeShellCommand("sfdo debug-mode-constraints displays=external,max_pixel_count=100")
        inOrder.verify(mockUiDevice).executeShellCommand("sfdo debug-mode-constraints")
    }

    @Test
    fun testFinished_noInteractions() {
        val statement = object : Statement() {
            override fun evaluate() {}
        }

        rule.apply(statement, description).evaluate()

        verifyNoInteractions(mockUiDevice)
    }

    @Test
    fun testGetDisplayActiveModes() {
        val dumpsysOutput = """
            Display 12345 (physical, "")
               activeMode: {id=1, hwcId=1, resolution=1920x1080, vsyncRate=60.00Hz, dpi=96.00x96.00, group=0, vrrConfig=null, hdrOutputType=NATIVE}
            Display 67890 (physical, "")
               activeMode: {id=2, hwcId=2, resolution=1280x720, vsyncRate=60.00Hz, dpi=96.00x96.00, group=0, vrrConfig=null, hdrOutputType=NATIVE}
        """.trimIndent()

        whenever(mockUiDevice.executeShellCommand("dumpsys SurfaceFlinger")).thenReturn(
            dumpsysOutput
        )

        val modes = rule.getDisplayActiveModes()

        assertThat(modes).containsExactly(
            "12345", ActiveDisplayMode(1920, 1080),
            "67890", ActiveDisplayMode(1280, 720)
        )
    }
}
