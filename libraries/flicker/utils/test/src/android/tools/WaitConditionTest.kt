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

package android.tools

import android.tools.traces.WaitCondition
import com.google.common.truth.Truth
import org.junit.Test

class WaitConditionTest {
    @Test
    fun canRetryOnException() {
        var callCount = 0
        val waitCondition =
            WaitCondition.Builder<String?>(retryLimit = 3) {
                    callCount++
                    if (callCount <= 2) {
                        throw IllegalStateException("Transient error")
                    }
                    "Success"
                }
                .withCondition("is Success") { it == "Success" }
                .build()

        val result = waitCondition.waitFor()
        Truth.assertThat(result).isTrue()
        Truth.assertThat(callCount).isEqualTo(3)
    }

    @Test
    fun failsWhenAlwaysException() {
        var callCount = 0
        val waitCondition =
            WaitCondition.Builder<String?>(retryLimit = 3) {
                    callCount++
                    throw IllegalStateException("Permanent error")
                }
                .withCondition("is Success") { it == "Success" }
                .build()

        val result = waitCondition.waitFor()
        Truth.assertThat(result).isFalse()
        Truth.assertThat(callCount).isEqualTo(4) // 0..3 is 4 attempts
    }
}
