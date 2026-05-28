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

import android.graphics.Rect
import android.util.Log
import android.util.Xml
import com.google.android.apps.common.testing.accessibility.framework.uielement.proto.AccessibilityHierarchyProtos.AccessibilityHierarchyProto
import com.google.android.apps.common.testing.accessibility.framework.uielement.proto.AccessibilityHierarchyProtos.ViewHierarchyElementProto
import com.google.android.apps.common.testing.accessibility.framework.uielement.proto.AccessibilityHierarchyProtos.WindowHierarchyElementProto
import com.google.android.apps.common.testing.accessibility.framework.uielement.proto.AndroidFrameworkProtos.CharSequenceProto
import java.io.IOException
import java.io.OutputStream
import org.xmlpull.v1.XmlSerializer

/**
 * Dumps an [AccessibilityHierarchyProto] to an XML-based accessibility tree file (UIX).
 *
 * This class is a functional port of `androidx.test.uiautomator.AccessibilityNodeInfoDumper` from
 * UiAutomator, adapted to use [AccessibilityHierarchyProto] as its data source instead of active
 * [android.view.accessibility.AccessibilityNodeInfo] objects.
 *
 * It attempts to produce an identical XML structure and format to facilitate compatibility with
 * existing tools that consume UiAutomator UI XML dumps.
 *
 * Due to differences between the runtime `AccessibilityNodeInfo` and the serialized
 * `AccessibilityHierarchyProto`, some dynamic states that are not captured in the proto (such as
 * `focused`, `selected`, `password`) are omitted in the output XML.
 *
 * @see androidx.test.uiautomator.AccessibilityNodeInfoDumper
 */
object AccessibilityXmlDumper {

    private const val TAG = "AccessibilityXmlDumper"

    private val NAF_EXCLUDED_CLASSES =
        arrayOf(
            "android.widget.GridView",
            "android.widget.GridLayout",
            "android.widget.ListView",
            "android.widget.TableLayout",
        )

    /**
     * Dumps the window hierarchy from the given [AccessibilityHierarchyProto] to the [OutputStream]
     * as XML.
     *
     * @param hierarchyProto The proto representing the accessibility hierarchy.
     * @param out The output stream to write the XML to.
     * @param displayId the id of the display containing this element
     * @throws IOException If an I/O error occurs.
     */
    @JvmStatic
    fun dumpHierarchy(
        hierarchyProto: AccessibilityHierarchyProto,
        out: OutputStream,
        displayId: Int,
    ) {
        try {
            val serializer: XmlSerializer = Xml.newSerializer()
            serializer.setFeature("http://xmlpull.org/v1/doc/features.html#indent-output", true)
            serializer.setOutput(out, "UTF-8")

            serializer.startDocument("UTF-8", true)
            serializer.startTag("", "hierarchy")

            // Rotation is not directly available in AccessibilityHierarchyProto.
            // Defaulting to "0" to match the format.
            serializer.attribute("", "rotation", "0")

            val deviceState = hierarchyProto.deviceState
            val displayWidth = deviceState.defaultDisplayInfo.realMetrics.widthPixels
            val displayHeight = deviceState.defaultDisplayInfo.realMetrics.heightPixels

            for (window in hierarchyProto.windowsList) {
                if (window.viewsCount > 0) {
                    val viewsMap = window.viewsList.associateBy { it.id }
                    val root = window.viewsList.find { it.parentId == -1 }
                    if (root != null) {
                        dumpNodeRec(
                            root,
                            window,
                            viewsMap,
                            serializer,
                            0,
                            displayWidth,
                            displayHeight,
                            displayId,
                        )
                    }
                }
            }

            serializer.endTag("", "hierarchy")
            serializer.endDocument()
        } catch (e: Exception) {
            throw IOException("Failed to dump hierarchy proto to XML", e)
        }
    }

    private fun dumpNodeRec(
        node: ViewHierarchyElementProto,
        window: WindowHierarchyElementProto,
        viewsMap: Map<Int, ViewHierarchyElementProto>,
        serializer: XmlSerializer,
        index: Int,
        displayWidth: Int,
        displayHeight: Int,
        displayId: Int,
    ) {
        serializer.startTag("", "node")

        if (!nafExcludedClass(node) && !nafCheck(node, viewsMap)) {
            serializer.attribute("", "NAF", true.toString())
        }

        serializer.attribute("", "index", index.toString())
        serializer.attribute("", "text", safeCharSeqToString(node.text))
        serializer.attribute("", "resource-id", node.resourceName ?: "")
        serializer.attribute("", "class", node.className ?: "")
        serializer.attribute("", "package", node.packageName ?: "")
        serializer.attribute("", "content-desc", safeCharSeqToString(node.contentDescription))
        serializer.attribute("", "checkable", node.checkable.toString())
        serializer.attribute("", "checked", node.checked.toString())
        serializer.attribute("", "clickable", node.clickable.toString())
        serializer.attribute("", "enabled", node.enabled.toString())
        serializer.attribute("", "focusable", node.focusable.toString())

        serializer.attribute("", "scrollable", node.scrollable.toString())
        serializer.attribute("", "long-clickable", node.longClickable.toString())

        serializer.attribute("", "visible-to-user", node.visibleToUser.toString())

        // Bounds calculation with clipping
        val bounds = getVisibleBoundsInScreen(node, window, displayWidth, displayHeight)
        serializer.attribute("", "bounds", formatBounds(bounds))

        serializer.attribute("", "drawing-order", node.drawingOrder.toString())

        val hintText = if (node.hasHintText()) safeCharSeqToString(node.hintText) else ""
        serializer.attribute("", "hint", hintText)

        serializer.attribute("", "display-id", displayId.toString())

        for ((i, childId) in node.childIdsList.withIndex()) {
            val child = viewsMap[childId]
            if (child != null) {
                if (child.visibleToUser) {
                    dumpNodeRec(
                        child,
                        window,
                        viewsMap,
                        serializer,
                        i,
                        displayWidth,
                        displayHeight,
                        displayId,
                    )
                } else {
                    Log.i(TAG, "Skipping invisible child: ${child.id}")
                }
            } else {
                Log.i(TAG, "Null child $childId, parent: ${node.id}")
            }
        }

        serializer.endTag("", "node")
    }

    private fun nafExcludedClass(node: ViewHierarchyElementProto): Boolean {
        val className = node.className ?: return false
        for (excludedClassName in NAF_EXCLUDED_CLASSES) {
            if (className.endsWith(excludedClassName)) {
                return true
            }
        }
        return false
    }

    private fun nafCheck(
        node: ViewHierarchyElementProto,
        viewsMap: Map<Int, ViewHierarchyElementProto>,
    ): Boolean {
        val isNaf =
            node.clickable &&
                node.enabled &&
                safeCharSeqToString(node.contentDescription).isEmpty() &&
                safeCharSeqToString(node.text).isEmpty()

        if (!isNaf) {
            return true
        }

        return childNafCheck(node, viewsMap)
    }

    private fun childNafCheck(
        node: ViewHierarchyElementProto,
        viewsMap: Map<Int, ViewHierarchyElementProto>,
    ): Boolean {
        for (childId in node.childIdsList) {
            val child = viewsMap[childId] ?: continue
            if (
                safeCharSeqToString(child.contentDescription).isNotEmpty() ||
                    safeCharSeqToString(child.text).isNotEmpty()
            ) {
                return true
            }
            if (childNafCheck(child, viewsMap)) {
                return true
            }
        }
        return false
    }

    private fun safeCharSeqToString(proto: CharSequenceProto?): String {
        if (proto == null) return ""
        return stripInvalidXMLChars(proto.text)
    }

    private fun stripInvalidXMLChars(cs: CharSequence): String {
        val ret = StringBuilder()
        var ch: Char
        for (i in 0 until cs.length) {
            ch = cs[i]
            if (
                (ch >= '\u0001' && ch <= '\u0008') ||
                    (ch >= '\u000b' && ch <= '\u000c') ||
                    (ch >= '\u000e' && ch <= '\u001f') ||
                    (ch >= '\u007f' && ch <= '\u0084') ||
                    (ch >= '\u0086' && ch <= '\u009f') ||
                    (ch >= '\ufdd0' && ch <= '\ufddf')
            ) {
                ret.append(".")
            } else {
                ret.append(ch)
            }
        }
        return ret.toString()
    }

    private fun getVisibleBoundsInScreen(
        view: ViewHierarchyElementProto,
        window: WindowHierarchyElementProto,
        displayWidth: Int,
        displayHeight: Int,
    ): Rect {
        val viewRect =
            Rect(
                view.boundsInScreen.left,
                view.boundsInScreen.top,
                view.boundsInScreen.right,
                view.boundsInScreen.bottom,
            )

        if (displayWidth > 0 && displayHeight > 0) {
            val displayRect = Rect(0, 0, displayWidth, displayHeight)
            intersectOrIgnore(viewRect, displayRect)
        }

        if (window.hasBoundsInScreen()) {
            val windowRect =
                Rect(
                    window.boundsInScreen.left,
                    window.boundsInScreen.top,
                    window.boundsInScreen.right,
                    window.boundsInScreen.bottom,
                )
            intersectOrIgnore(viewRect, windowRect)
        }

        return viewRect
    }

    private fun intersectOrIgnore(target: Rect, bounds: Rect) {
        if (!target.intersect(bounds)) {
            Log.v(TAG, "No overlap between $target and $bounds. Ignoring.")
        }
    }

    private fun formatBounds(rect: Rect): String {
        return "[${rect.left},${rect.top}][${rect.right},${rect.bottom}]"
    }
}
