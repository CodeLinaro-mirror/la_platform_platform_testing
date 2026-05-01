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

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.mockito.Mockito
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** Unit tests for [DisplayManagerRule]. */
class DisplayManagerRuleTest {
    private val description = Description.createTestDescription("class", "method")
    private val mockDisplayManager = mock<DisplayManager>()
    private val mockContext = mock<Context>()
    private val mockUiDevice = mock<UiDevice>()

    @Before
    fun before() {
        whenever(mockContext.getSystemService(DisplayManager::class.java)).thenReturn(
            mockDisplayManager
        )
    }

    @Test
    fun testSetUserPreferredDisplayMode() {
        val rule = DisplayManagerRule(
            context = mockContext,
            uiDevice = mockUiDevice
        )

        val mockMode = mock<Display.Mode>()

        val statement = object : Statement() {
            override fun evaluate() {
                rule.setUserPreferredDisplayMode(1, mockMode, true)
            }
        }

        rule.apply(statement, description).evaluate()

        verify(mockDisplayManager, Mockito.times(1))
            .setUserPreferredDisplayMode(1, mockMode, true)

        verify(mockUiDevice).executeShellCommand("cmd display clear-user-preferred-display-mode 1")
    }

    @Test
    fun testSetUserPreferredDisplayMode_multipleDisplays() {
        val rule = DisplayManagerRule(
            context = mockContext,
            uiDevice = mockUiDevice
        )

        val mockMode1 = mock<Display.Mode>()
        val mockMode2 = mock<Display.Mode>()

        val statement = object : Statement() {
            override fun evaluate() {
                rule.setUserPreferredDisplayMode(1, mockMode1, true)
                rule.setUserPreferredDisplayMode(2, mockMode2, false)
            }
        }

        rule.apply(statement, description).evaluate()

        verify(mockDisplayManager, Mockito.times(1))
            .setUserPreferredDisplayMode(1, mockMode1, true)
        verify(mockDisplayManager, Mockito.times(1))
            .setUserPreferredDisplayMode(2, mockMode2, false)

        verify(mockUiDevice).executeShellCommand("cmd display clear-user-preferred-display-mode 1")
        verify(mockUiDevice).executeShellCommand("cmd display clear-user-preferred-display-mode 2")
    }

    @Test
    fun testFinished_noInteractions() {
        val rule = DisplayManagerRule(
            context = mockContext,
            uiDevice = mockUiDevice
        )

        val statement = object : Statement() {
            override fun evaluate() {}
        }

        rule.apply(statement, description).evaluate()

        Mockito.verifyNoInteractions(mockDisplayManager)
        Mockito.verifyNoInteractions(mockUiDevice)
    }
}
