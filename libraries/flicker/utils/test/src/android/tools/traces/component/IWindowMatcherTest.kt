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

import android.tools.Cache
import android.tools.traces.parsers.perfetto.Args
import android.tools.traces.parsers.perfetto.WindowContainerBuilder
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** To run this test: `atest FlickerLibUtilsTest:IWindowMatcherTest` */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class IWindowMatcherTest {

    @Before
    fun before() {
        Cache.clear()
    }

    @Test
    fun testFilterWindows() {
        val matcher1 = ComponentNameMatcher("com.example", "com.example.Activity1")
        val window1 =
            WindowContainerBuilder()
                .setArgs(getWindowContainerArgs(prefix = "window"))
                .setTitle("com.example/.Activity1")
                .setToken(123)
                .setIsVisible(true)
                .setContainerType(WindowContainerBuilder.WINDOW_STATE)
                .build()
        val window2 =
            WindowContainerBuilder()
                .setArgs(getWindowContainerArgs(prefix = "window"))
                .setTitle("com.other/.Activity2")
                .setToken(456)
                .setIsVisible(true)
                .setContainerType(WindowContainerBuilder.WINDOW_STATE)
                .build()

        val matched = matcher1.filterWindows(listOf(window1, window2))
        assertThat(matched).containsExactly(window1)
    }

    @Test
    fun testOrWindowMatcher() {
        val matcher1 = ComponentNameMatcher("com.example", "com.example.Activity1") as IWindowMatcher
        val matcher2 = ComponentNameMatcher("com.other", "com.other.Activity2") as IWindowMatcher
        val orMatcher = matcher1.or(matcher2)

        val window1 =
            WindowContainerBuilder()
                .setArgs(getWindowContainerArgs(prefix = "window"))
                .setTitle("com.example/.Activity1")
                .setToken(123)
                .setIsVisible(true)
                .setContainerType(WindowContainerBuilder.WINDOW_STATE)
                .build()
        val window2 =
            WindowContainerBuilder()
                .setArgs(getWindowContainerArgs(prefix = "window"))
                .setTitle("com.other/.Activity2")
                .setToken(456)
                .setIsVisible(true)
                .setContainerType(WindowContainerBuilder.WINDOW_STATE)
                .build()
        val window3 =
            WindowContainerBuilder()
                .setArgs(getWindowContainerArgs(prefix = "window"))
                .setTitle("com.unrelated/.Activity3")
                .setToken(789)
                .setIsVisible(true)
                .setContainerType(WindowContainerBuilder.WINDOW_STATE)
                .build()

        assertThat(orMatcher.windowMatchesAnyOf(window1)).isTrue()
        assertThat(orMatcher.windowMatchesAnyOf(window2)).isTrue()
        assertThat(orMatcher.windowMatchesAnyOf(window3)).isFalse()

        assertThat(orMatcher.toWindowIdentifier())
            .isEqualTo("com.example/com.example.Activity1 or com.other/com.other.Activity2")
    }

    companion object {
        private fun getWindowContainerArgs(prefix: String = ""): Args {
            val args = Args()
            val windowContainerPrefix = makeKey(prefix, "window_container")
            args.add(makeKey(windowContainerPrefix, "orientation"), "2", "int")
            args.add(makeKey(windowContainerPrefix, "surface_control", "layer_id"), "45", "int")
            return args
        }

        private fun makeKey(vararg parts: String): String {
            return parts.filter { it.isNotEmpty() }.joinToString(".")
        }
    }
}
