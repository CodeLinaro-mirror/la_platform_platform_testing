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

import android.graphics.Bitmap
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityHierarchyCheckResult
import com.google.android.apps.common.testing.accessibility.framework.integrations.common.AccessibilityValidatorBase.AccessibilityCheckResults
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.junit.runner.Description

/** Writes accessibility check results and artifacts to disk. */
class ResultsWriter {
    private val timeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss.SSSX").withZone(ZoneOffset.UTC)

    private var testName: String = "SUITE.EntireClassExecution"
    private val annotator =
        ScreenshotAnnotator(InstrumentationRegistry.getInstrumentation().targetContext)

    /** Sets the test description to be used for naming output files. */
    fun setTestDescription(description: Description) {
        testName = getClassAndMethodName(description)
    }

    /**
     * Saves a report with the screenshot and accessibility hierarchy to disk.
     *
     * @param checkResults The check results record.
     */
    fun saveResults(
        checkResults:
            AccessibilityCheckResults<AccessibilityNodeInfo, AccessibilityHierarchyCheckResult>
    ) {
        saveResults(
            checkResults.element,
            checkResults.results,
            (checkResults.parameters.screenCapture as? BitmapImage)?.bitmap,
        )
    }

    /**
     * Saves a report with the screenshot and accessibility hierarchy to disk.
     *
     * @param element The root element of the hierarchy.
     * @param results The list of check results
     * @param screenshot The screenshot to save, or null if none.
     */
    fun saveResults(
        element: AccessibilityNodeInfo,
        results: List<AccessibilityHierarchyCheckResult>,
        screenshot: Bitmap?,
    ) {
        val severeResults =
            results.filter {
                it.type == AccessibilityCheckResult.AccessibilityCheckResultType.ERROR
            }
        if (severeResults.isEmpty()) return

        val timestamp = timeFormatter.format(Instant.now())

        // Save screenshot with all results overlaid on top
        if (screenshot != null) {
            val screenshotFile = artifactFile(timestamp, "screenshot", "png")
            try {
                val annotatedScreenshot = annotator.annotateScreenshot(screenshot, severeResults)
                FileOutputStream(screenshotFile).use { out ->
                    if (!annotatedScreenshot.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IOException("Failed to compress bitmap")
                    }
                }
            } catch (e: IOException) {
                Log.e(TAG, "Failed to save screenshot", e)
            }
        }

        // Dump accessibility hierarchy from the immutable tree upon which the check is based
        try {
            val displayId = element.window?.displayId ?: Display.DEFAULT_DISPLAY
            val hierarchyElement = severeResults.first().element
            if (hierarchyElement != null) {
                val hierarchyProto = hierarchyElement.window.accessibilityHierarchy.toProto()
                val uixFile = artifactFile(timestamp, "hierarchy", "uix")
                FileOutputStream(uixFile).use { out ->
                    AccessibilityXmlDumper.dumpHierarchy(hierarchyProto, out, displayId)
                }
            } else {
                Log.e(TAG, "First severe result has null element, cannot dump hierarchy")
                throw IllegalStateException("AccessibilityHierarchyCheckResult.element is null")
            }
        } catch (e: IOException) {
            Log.e(TAG, "Failed to save accessibility hierarchy", e)
        }
    }

    private fun artifactFile(timestamp: String, suffix: String, ext: String): File {
        val fileName = "accessibilityCheck-$testName-$timestamp-$suffix.$ext"
        return File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, fileName)
    }

    companion object {
        private const val TAG = "ResultsWriter"

        private fun getClassAndMethodName(description: Description): String {
            val methodName = description.methodName ?: "EntireClassExecution"
            val testClass = description.testClass
            val className = testClass?.simpleName ?: "SUITE"
            return "$className.$methodName"
        }
    }
}
