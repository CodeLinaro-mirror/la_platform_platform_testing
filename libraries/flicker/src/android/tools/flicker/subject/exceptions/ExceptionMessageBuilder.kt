/*
 * Copyright (C) 2023 The Android Open Source Project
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

package android.tools.flicker.subject.exceptions

import android.tools.Timestamp
import android.tools.Timestamps
import android.tools.flicker.assertions.Fact
import android.tools.flicker.subject.FlickerSubject
import android.tools.io.Reader
import android.tools.traces.formatRealTimestamp

/** Class to build flicker exception messages */
class ExceptionMessageBuilder {
    private var timestamp = Timestamps.empty()
    private var expected = ""
    private var expectedLabel = "Expected"
    private var actual = mutableListOf<String>()
    private var actualLabel = "Actual"
    private var headerDescription = ""
    private var extraDescription = mutableListOf<Fact>()
    private var customSections = mutableMapOf<String, List<String>>()
    private var reader: Reader? = null

    fun forSubject(value: FlickerSubject) = apply {
        setTimestamp(value.timestamp)
        addExtraDescription(value.selfFacts)
        val reader = value.reader
        if (reader != null) {
            setReader(reader)
        }
    }

    fun forInvalidElement(elementName: String, expectElementExists: Boolean) =
        setMessage("$elementName should ${if (expectElementExists) "" else "not "}exist")
            .setExpected(elementName)

    fun forIncorrectVisibility(elementName: String, expectElementVisible: Boolean) =
        setMessage("$elementName should ${if (expectElementVisible) "" else "not "}be visible")
            .setExpected(elementName)
            .setExpectedLabel("Searching for")
            .setActualLabel("Found")

    fun forIncorrectOcclusion(elementName: String, expectElementOccluded: Boolean) =
        setMessage("$elementName should ${if (expectElementOccluded) "" else "not "}be occluded")
            .setExpected(elementName)
            .setExpectedLabel("Searching for")
            .setActualLabel("Found")

    fun forInvalidProperty(propertyName: String) = setMessage("Incorrect value for $propertyName")

    fun forIncorrectRegion(propertyName: String) = setMessage("Incorrect $propertyName")

    fun setTimestamp(value: Timestamp) = apply { timestamp = value }

    fun setMessage(value: String) = apply { headerDescription = value }

    fun setExpected(value: Any?) = apply { expected = value?.toString() ?: "null" }

    fun setExpectedLabel(value: String) = apply { expectedLabel = value }

    fun setActual(value: Collection<String>) = apply { actual.addAll(value) }

    fun setActual(value: Any?) = setActual(listOf(value?.toString() ?: "null"))

    fun setActualLabel(value: String) = apply { actualLabel = value }

    fun addSection(title: String, content: Collection<String>) = apply {
        customSections[title] = content.toList()
    }

    fun setReader(value: Reader) = apply {
        if (this.reader == value) {
            return@apply
        }
        this.reader = value
        for (artifact in value.artifacts) {
            addExtraDescription("${artifact.type} Artifact", artifact)
        }
    }

    fun addExtraDescription(key: String, value: Any?) = addExtraDescription(Fact(key, value))

    fun addExtraDescription(vararg value: Fact) = addExtraDescription(value.toList())

    fun addExtraDescription(value: Collection<Fact>) = apply { extraDescription.addAll(value) }

    fun addHint(hint: String) = apply { addSection("Debugging Hint", listOf(hint)) }

    fun build(): String = buildString {
        if (headerDescription.isNotEmpty()) {
            appendLine(headerDescription)
            appendLine()
        }

        if (!timestamp.isEmpty) {
            appendLine("Where?")
            val converter = reader?.getTimestampConverter()
            val realtime =
                if (converter != null && !timestamp.isEmpty) {
                    converter.toRealTime(timestamp.bootTimeNanos)
                } else {
                    null
                }

            if (realtime != null) {
                appendLine("${formatRealTimestamp(realtime)} (${realtime}ns)".prependIndent("\t"))
            } else {
                appendLine(timestamp.toString().prependIndent("\t"))
            }
        }

        if (expected.isNotEmpty() || actual.isNotEmpty() || customSections.isNotEmpty()) {
            appendLine()
            appendLine("What?")
        }

        if (expected.isNotEmpty()) {
            append("$expectedLabel: ".prependIndent("\t"))
            appendLine(expected)
        }

        actual
            .filter { it.isNotEmpty() }
            .forEach {
                val lines = it.split("\n").flatMap { line -> line.chunked(MAX_LINE_LENGTH) }
                if (lines.size > 1) {
                    appendLine("$actualLabel: ".prependIndent("\t"))
                    lines.forEach { line -> appendLine(line.prependIndent("\t\t")) }
                } else {
                    append("$actualLabel: ".prependIndent("\t"))
                    appendLine(it)
                }
            }

        customSections.forEach { (title, content) ->
            if (content.isNotEmpty()) {
                append("$title: ".prependIndent("\t"))
                if (content.size == 1 && content.first().length < MAX_LINE_LENGTH) {
                    appendLine(content.first())
                } else {
                    appendLine()
                    content.forEach { line -> appendLine(line.prependIndent("\t\t")) }
                }
            }
        }

        if (extraDescription.isNotEmpty()) {
            appendLine()
            appendLine("Other information")
            extraDescription.forEach { fact ->
                val value = fact.value
                val formattedValue =
                    if (value is Timestamp) {
                        val converter = reader?.getTimestampConverter()
                        val realtime =
                            if (converter != null && !value.isEmpty) {
                                converter.toRealTime(value.bootTimeNanos)
                            } else {
                                null
                            }
                        if (realtime != null) {
                            "${formatRealTimestamp(realtime)} (${realtime}ns)"
                        } else {
                            value.toString()
                        }
                    } else {
                        value?.toString() ?: ""
                    }
                val factStr =
                    if (formattedValue.isEmpty()) fact.key else "${fact.key}: $formattedValue"
                appendLine(factStr.prependIndent("\t"))
            }
        }

        appendLine()
        appendLine("Check the test run artifacts for trace files")
    }

    companion object {
        private const val MAX_LINE_LENGTH = 100
    }
}
