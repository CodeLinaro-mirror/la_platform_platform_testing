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

package platform.test.motion.experimental.compose.assertions

import androidx.compose.ui.geometry.Offset
import platform.test.motion.experimental.assertions.Signal
import platform.test.motion.experimental.assertions.vocabulary.map

/**
 * Derives a [Signal] extracting the horizontal [Offset.x] coordinate in pixels.
 *
 * @return signal streaming x-coordinates
 */
fun Signal<Offset>.x(): Signal<Float> = map("$label.x") { it.x }

/**
 * Derives a [Signal] extracting the vertical [Offset.y] coordinate in pixels.
 *
 * @return signal streaming y-coordinates
 */
fun Signal<Offset>.y(): Signal<Float> = map("$label.y") { it.y }
