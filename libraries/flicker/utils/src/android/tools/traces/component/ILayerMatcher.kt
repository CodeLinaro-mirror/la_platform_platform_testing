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

import android.tools.traces.surfaceflinger.Layer
import java.util.function.Predicate

interface ILayerMatcher {
    fun or(other: ILayerMatcher): ILayerMatcher {
        return OrLayerMatcher(listOf(this, other))
    }

    /**
     * @param layer to search
     * @return if any of the components matches [layer]
     */
    fun layerMatchesAnyOf(layer: Layer): Boolean = layerMatchesAnyOf(listOf(layer))

    /**
     * @param layers to search
     * @return if any of the components matches any of [layers]
     */
    fun layerMatchesAnyOf(layers: Collection<Layer>): Boolean

    /**
     * @return an identifier string that provides enough information to determine which layers the
     *     matcher is looking to match. Mostly used for debugging purposes in error messages.
     */
    fun toLayerIdentifier(): String

    /**
     * @param layers Collection of layers check for matches
     * @param condition A function taking the matched layers of a base level component and returning
     *     true or false base on if the check succeeded.
     * @return true iff all the check condition is satisfied according to the ComponentMatcher's
     *     defined execution of it.
     */
    fun check(layers: Collection<Layer>, condition: Predicate<Collection<Layer>>): Boolean

    fun filterLayers(layers: Collection<Layer>): Collection<Layer> =
        layers.filter { layerMatchesAnyOf(it) }
}
