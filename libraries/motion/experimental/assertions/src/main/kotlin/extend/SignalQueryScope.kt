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

@file:OptIn(ExperimentalContracts::class)

package platform.test.motion.experimental.assertions.extend

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract
import platform.test.motion.experimental.assertions.SignalQuery

/**
 * Defines a custom query on a [SignalQuery].
 *
 * @param description contextual label describing the query
 * @param block query logic executed within [SignalQueryScope]
 * @return result of [block]
 */
fun <T, R> SignalQuery<T>.defineQuery(description: String, block: SignalQueryScope<T>.() -> R): R {
    require(this is SignalQueryScope<T>)
    return withContext(context.child(description)).run(block)
}

/**
 * Extension scope for executing eager queries on a [SignalView].
 *
 * @property signalView windowed view of the queried signal
 */
class SignalQueryScope<T>
internal constructor(val signalView: SignalView<T>, internal val context: EvaluationContext) :
    SignalQuery<T> {

    /**
     * Returns a new scope bound to [context].
     *
     * @param context new evaluation context
     * @return scope with updated context
     */
    fun withContext(context: EvaluationContext): SignalQueryScope<T> =
        SignalQueryScope(signalView, context)

    /**
     * Aborts the active query scope with [reason].
     *
     * @param reason explanation of why the query could not resolve
     * @throws QueryFailedException always thrown to abort the query
     */
    fun fail(reason: String): Nothing =
        throw QueryFailedException(context.currentDescription, signalView, reason)

    /**
     * Aborts the query if [condition] is true.
     *
     * @param condition failure condition to check
     * @param lazyReason explanation supplier evaluated if [condition] is true
     * @throws QueryFailedException if [condition] is true
     */
    fun failIf(condition: Boolean, lazyReason: () -> String = { "query requirement failed" }) {
        contract { returns() implies !condition }
        if (condition) {
            fail(lazyReason())
        }
    }

    /**
     * Returns [value] or aborts the query if [value] is null.
     *
     * @param value nullable value to check
     * @param lazyReason explanation supplier evaluated if [value] is null
     * @return non-null [value]
     * @throws QueryFailedException if [value] is null
     */
    fun <R : Any> failIfNull(
        value: R?,
        lazyReason: () -> String = { "required value was null" },
    ): R {
        contract { returns() implies (value != null) }
        if (value == null) {
            fail(lazyReason())
        }
        return value
    }
}

internal class QueryFailedException(
    val queryDescription: String,
    val signalView: SignalView<*>,
    val reason: String,
) : RuntimeException(null, null, false, false)
