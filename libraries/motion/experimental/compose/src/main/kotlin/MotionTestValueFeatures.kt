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

package platform.test.motion.experimental.compose

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import kotlin.jvm.JvmName
import kotlin.reflect.typeOf
import platform.test.motion.compose.values.MotionTestValueKey
import platform.test.motion.experimental.timeseries.FeatureKey
import platform.test.motion.experimental.timeseries.recording.FrameSampleScope

/**
 * [FeatureKey] representation of this [MotionTestValueKey], capturing its semantics property name
 * and reified value type [T].
 */
inline val <reified T> MotionTestValueKey<T>.featureKey: FeatureKey<T>
    get() = FeatureKey(semanticsPropertyKey.name, typeOf<T>())

/**
 * Returns a [SemanticsMatcher] matching nodes that define [motionTestValueKey].
 *
 * @param motionTestValueKey key identifying the semantics property to match
 * @return matcher verifying the presence of the property
 */
fun <T> hasMotionTestValue(motionTestValueKey: MotionTestValueKey<T>): SemanticsMatcher =
    SemanticsMatcher.keyIsDefined(motionTestValueKey.semanticsPropertyKey)

/**
 * Samples the motion test value associated with [key] on this semantics node.
 *
 * If the semantics property is not present on the node, records an absent data point.
 *
 * @param key key identifying the semantics property to sample
 */
@JvmName("motionTestValueFeatureOnNode")
inline fun <reified T> FrameSampleScope<SemanticsNode>.motionTestValueFeature(
    key: MotionTestValueKey<T>
) {
    feature(key.featureKey) { node ->
        if (!node.config.contains(key.semanticsPropertyKey)) absent()
        else node.config[key.semanticsPropertyKey]
    }
}

/**
 * Samples the motion test value associated with [key] by locating the unique semantics node that
 * defines it under this [MotionCaptureRoot].
 *
 * @param key key identifying the semantics property to locate and sample
 */
@JvmName("motionTestValueFeatureOnRoot")
inline fun <reified T> FrameSampleScope<MotionCaptureRoot>.motionTestValueFeature(
    key: MotionTestValueKey<T>
) {
    onNode(hasMotionTestValue(key)) { motionTestValueFeature(key) }
}
