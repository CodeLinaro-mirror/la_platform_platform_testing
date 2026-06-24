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

package android.tools.traces.surfaceflinger

import android.tools.Timestamp
import android.tools.Trace

class TransactionsTrace(override val entries: Collection<TransactionsTraceEntry>) :
    Trace<TransactionsTraceEntry> {

    init {
        val entriesList = entries.toList()
        val failIndex =
            entriesList
                .zipWithNext { prev, next ->
                    prev.timestamp.bootTimeNanos <= next.timestamp.bootTimeNanos
                }
                .indexOfFirst { !it }

        require(failIndex == -1) {
            val failEntry = entriesList[failIndex]
            val nextEntry = entriesList[failIndex + 1]

            val start = if (failIndex - 5 < 0) 0 else failIndex - 5
            val end = if (failIndex + 5 >= entriesList.size) entriesList.size - 1 else failIndex + 5
            val window = entriesList.subList(start, end + 1)

            "Transaction timestamp not always increasing at timestamp ${failEntry.timestamp} " +
                "(next is ${nextEntry.timestamp}). " +
                "Window: [${window.joinToString { it.timestamp.toString() }}]"
        }
    }

    val allTransactions: Collection<Transaction> = entries.flatMap { it.transactions }

    override fun slice(startTimestamp: Timestamp, endTimestamp: Timestamp): TransactionsTrace {
        return TransactionsTrace(
            entries
                .dropWhile { it.timestamp < startTimestamp }
                .dropLastWhile { it.timestamp > endTimestamp }
        )
    }
}
