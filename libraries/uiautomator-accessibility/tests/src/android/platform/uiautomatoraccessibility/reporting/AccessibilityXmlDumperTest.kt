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
package android.platform.uiautomatoraccessibility.reporting

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.device.loggers.TestLogData
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccessibilityXmlDumperTest {

    private val uiAutomation = getUiAutomation()
    private lateinit var device: UiDevice

    @get:Rule val logs = TestLogData()

    @get:Rule val activityRule = ActivityScenarioRule(TestActivity::class.java)

    @Before
    fun setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    @Test
    fun testDumpMatchesOriginalDumper() {
        activityRule.scenario.onActivity { activity ->
            // Get the root view of the activity to verify it's laid out
            val rootLayout = activity.findViewById<LinearLayout>(100)
            assertThat(rootLayout).isNotNull()
            assertThat(rootLayout.width).isGreaterThan(0)
            assertThat(rootLayout.height).isGreaterThan(0)

            val found = device.wait(Until.hasObject(By.text("Hello World")), 5000)
            assertThat(found).isTrue()
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val context = instrumentation.targetContext // Use targetContext for app resources

            // 1. Build hierarchy from the entire screen's windows to match UiDevice's scope
            val windows = getWindowsOnAllDisplays(uiAutomation).toMutableList()
            assertThat(windows).isNotEmpty()

            // find our window and move it first, since that's what UiAutomator does
            val targetPackage = context.packageName
            val ourWindowIndex =
                windows.indexOfFirst { window ->
                    val root = window.root
                    val isMatch = root?.packageName?.toString() == targetPackage
                    isMatch
                }
            if (ourWindowIndex > 0) {
                val ourWindow = windows.removeAt(ourWindowIndex)
                windows.add(0, ourWindow)
            }
            val hierarchy = AccessibilityHierarchyAndroid.newBuilder(windows, context).build()
            val proto = hierarchy.toProto()

            val ourOut = ByteArrayOutputStream()
            val displayId = activity.display?.displayId ?: 0
            AccessibilityXmlDumper.dumpHierarchy(proto, ourOut, displayId)
            val ourXml = ourOut.toString("UTF-8")

            // 2. Dump using the real UiDevice (uses the initialized 'device' field)
            val originalOut = ByteArrayOutputStream()
            device.dumpWindowHierarchy(originalOut)
            val originalXml = originalOut.toString("UTF-8")

            // Log the XMLs for debugging
            android.util.Log.d(TAG, "Our XML:\n$ourXml")
            android.util.Log.d(TAG, "Original XML:\n$originalXml")

            val ourXmlFile = File(context.filesDir, "our_hierarchy.xml")
            ourXmlFile.writeText(ourXml)
            logs.addTestLog("our_hierarchy", ourXmlFile)

            val originalXmlFile = File(context.filesDir, "original_hierarchy.xml")
            originalXmlFile.writeText(originalXml)
            logs.addTestLog("original_hierarchy", originalXmlFile)

            val screenshotFile = File(context.filesDir, "screenshot.png")
            device.takeScreenshot(screenshotFile)
            logs.addTestLog("screenshot", screenshotFile)

            // 3. Compare the XMLs (sanitizing original XML to remove omitted attributes, and
            // sanitizing time and cellular bars in both)
            val sanitizedOurXml = sanitizeTimeAndCellular(ourXml)
            val sanitizedOriginalXml = sanitizeTimeAndCellular(removeOmittedAttributes(originalXml))
            assertThat(sanitizedOurXml).isEqualTo(sanitizedOriginalXml)

            assertThat(originalXml).contains("text=\"Hello World\"")
            assertThat(originalXml).contains("text=\"CLICK ME\"")

            assertThat(ourXml).contains("text=\"Hello World\"")
            assertThat(ourXml).contains("text=\"CLICK ME\"")
            assertThat(ourXml).contains("class=\"android.widget.TextView\"")
            assertThat(ourXml).contains("class=\"android.widget.Button\"")

            assertThat(ourXml).doesNotContain("focused=")
            assertThat(ourXml).doesNotContain("selected=")
            assertThat(ourXml).doesNotContain("password=")
        }
    }

    companion object {
        private const val TAG = "A11yXmlDumperTest"
        private var mCachedServiceFlags =
            AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS

        // Copied from UiDevice.java and fixed
        fun getUiAutomation(): UiAutomation {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val uiAutomation = instrumentation.getUiAutomation()
            val info = uiAutomation.serviceInfo
            info.flags = info.flags or mCachedServiceFlags
            uiAutomation.serviceInfo = info
            return uiAutomation
        }

        fun getWindowsOnAllDisplays(uiAutomation: UiAutomation): List<AccessibilityWindowInfo> {
            val windowList = mutableListOf<AccessibilityWindowInfo>()
            val allWindows = uiAutomation.getWindowsOnAllDisplays()
            for (index in 0 until allWindows.size()) {
                windowList.addAll(allWindows.valueAt(index))
            }
            return windowList
        }

        /**
         * Removes attributes from the XML that are omitted in the proto-based dumper.
         *
         * Due to differences between runtime AccessibilityNodeInfo and the serialized
         * AccessibilityHierarchyProto, some dynamic states (focused, selected, password) are not
         * captured in the proto. To avoid misleading consumers with default 'false' values, these
         * attributes are omitted from the proto-based XML dump.
         *
         * When comparing with the original UiAutomator dump (which includes these attributes,
         * typically as 'false'), we must remove them to perform a fair comparison of the rest of
         * the hierarchy.
         */
        private fun removeOmittedAttributes(xml: String): String {
            val pattern = """\s+(focused|selected|password)="[^"]*"""".toRegex()
            return xml.replace(pattern, "")
        }

        private fun sanitizeTimeAndCellular(xml: String): String {
            val timePattern = """\b\d{1,2}:\d{2}\b""".toRegex()
            val cellularPattern = """(?i)cellular, .*? bars?""".toRegex()
            return xml.replace(timePattern, "00:00").replace(cellularPattern, "Cellular, 0 bars")
        }
    }
}
