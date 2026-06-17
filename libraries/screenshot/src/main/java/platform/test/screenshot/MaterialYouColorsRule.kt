/*
 * Copyright 2022 The Android Open Source Project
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

package platform.test.screenshot

import android.content.Context
import android.util.SparseIntArray
import android.widget.RemoteViews
import androidx.annotation.VisibleForTesting
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * A rule to overload the target context system colors by [colors].
 *
 * This is especially useful to apply the colors before you start an activity using an
 * [ActivityScenarioRule] or any other rule, given that the colors must be [applied]
 * [MaterialYouColors.apply] *before* doing any resource resolution.
 */
class MaterialYouColorsRule(private val colors: MaterialYouColors = MaterialYouColors.GreenBlue) :
    TestRule {
    override fun apply(base: Statement, description: Description): Statement {
        return object : Statement() {
            override fun evaluate() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val colorResources = RemoteViews.ColorResources.create(context, colors.colors)
                colorResources?.apply(context)
                try {
                    base.evaluate()
                } finally {
                    if (colorResources != null) {
                        runCatching {
                                val loaderField =
                                    colorResources.javaClass.getDeclaredField("mLoader")
                                loaderField.isAccessible = true
                                val loader =
                                    loaderField.get(colorResources)
                                        as android.content.res.loader.ResourcesLoader
                                context.resources.removeLoaders(loader)
                            }
                            .onFailure { e ->
                                android.util.Log.w(
                                    "MaterialYouColorsRule",
                                    "Failed to remove color resources loader",
                                    e,
                                )
                            }
                    }
                }
            }
        }
    }
}

/**
 * A util class to overload the Material You colors of a [Context] to some fixed values. This can be
 * used by screenshot tests so that device-specific colors don't impact the outcome of the test.
 *
 * @see apply
 */
class MaterialYouColors(@get:VisibleForTesting val colors: SparseIntArray) {
    /**
     * Apply these colors to [context].
     *
     * Important: No resource resolution must have be done on the context given to that method.
     */
    fun apply(context: Context) {
        RemoteViews.ColorResources.create(context, colors)?.apply(context)
    }

    companion object {
        /**
         * An instance of [MaterialYouColors] with green/blue colors seed, that can be used directly
         * by tests.
         */
        val GreenBlue = fromColors(GREEN_BLUE)

        private fun fromColors(colorMap: Map<Int, Int>): MaterialYouColors {
            val sparseArray = SparseIntArray(colorMap.size)

            colorMap.forEach { (resourceId, colorValue) -> sparseArray.put(resourceId, colorValue) }

            return MaterialYouColors(sparseArray)
        }
    }
}

/**
 * Some green/blue colors, extracted using 0xB1EBFF as seed color and "FRUIT_SALAD" as theme style.
 */
private val GREEN_BLUE: Map<Int, Int> =
    mapOf(
        // --- Neutral 1 Palette ---
        android.R.color.system_neutral1_0 to 0xFFFFFFFF.toInt(),
        android.R.color.system_neutral1_10 to 0xFFF9FDFF.toInt(),
        android.R.color.system_neutral1_50 to 0xFFE6F3F8.toInt(),
        android.R.color.system_neutral1_100 to 0xFFD8E4EA.toInt(),
        android.R.color.system_neutral1_200 to 0xFFBCC8CD.toInt(),
        android.R.color.system_neutral1_300 to 0xFFA1ADB2.toInt(),
        android.R.color.system_neutral1_400 to 0xFF879397.toInt(),
        android.R.color.system_neutral1_500 to 0xFF6C787D.toInt(),
        android.R.color.system_neutral1_600 to 0xFF556065.toInt(),
        android.R.color.system_neutral1_700 to 0xFF3D494D.toInt(),
        android.R.color.system_neutral1_800 to 0xFF273236.toInt(),
        android.R.color.system_neutral1_900 to 0xFF121D21.toInt(),
        android.R.color.system_neutral1_1000 to 0xFF000000.toInt(),

        // --- Neutral 2 Palette ---
        android.R.color.system_neutral2_0 to 0xFFFFFFFF.toInt(),
        android.R.color.system_neutral2_10 to 0xFFF9FDFF.toInt(),
        android.R.color.system_neutral2_50 to 0xFFDCF5FE.toInt(),
        android.R.color.system_neutral2_100 to 0xFFCEE6F0.toInt(),
        android.R.color.system_neutral2_200 to 0xFFB3CAD3.toInt(),
        android.R.color.system_neutral2_300 to 0xFF98AFB8.toInt(),
        android.R.color.system_neutral2_400 to 0xFF7D949D.toInt(),
        android.R.color.system_neutral2_500 to 0xFF637A82.toInt(),
        android.R.color.system_neutral2_600 to 0xFF4B626A.toInt(),
        android.R.color.system_neutral2_700 to 0xFF344A52.toInt(),
        android.R.color.system_neutral2_800 to 0xFF1D343B.toInt(),
        android.R.color.system_neutral2_900 to 0xFF061E25.toInt(),
        android.R.color.system_neutral2_1000 to 0xFF000000.toInt(),

        // --- Accent 1 Palette ---
        android.R.color.system_accent1_0 to 0xFFFFFFFF.toInt(),
        android.R.color.system_accent1_10 to 0xFFF4FFF7.toInt(),
        android.R.color.system_accent1_50 to 0xFFBBFFE2.toInt(),
        android.R.color.system_accent1_100 to 0xFF83F8CD.toInt(),
        android.R.color.system_accent1_200 to 0xFF66DBB2.toInt(),
        android.R.color.system_accent1_300 to 0xFF47BF98.toInt(),
        android.R.color.system_accent1_400 to 0xFF20A37E.toInt(),
        android.R.color.system_accent1_500 to 0xFF008666.toInt(),
        android.R.color.system_accent1_600 to 0xFF006C51.toInt(),
        android.R.color.system_accent1_700 to 0xFF00513C.toInt(),
        android.R.color.system_accent1_800 to 0xFF003829.toInt(),
        android.R.color.system_accent1_900 to 0xFF002116.toInt(),
        android.R.color.system_accent1_1000 to 0xFF000000.toInt(),

        // --- Accent 2 Palette ---
        android.R.color.system_accent2_0 to 0xFFFFFFFF.toInt(),
        android.R.color.system_accent2_10 to 0xFFF4FFF7.toInt(),
        android.R.color.system_accent2_50 to 0xFFBBFFE2.toInt(),
        android.R.color.system_accent2_100 to 0xFFA5F2D3.toInt(),
        android.R.color.system_accent2_200 to 0xFF8AD6B7.toInt(),
        android.R.color.system_accent2_300 to 0xFF6FBA9D.toInt(),
        android.R.color.system_accent2_400 to 0xFF549E83.toInt(),
        android.R.color.system_accent2_500 to 0xFF378369.toInt(),
        android.R.color.system_accent2_600 to 0xFF196B52.toInt(),
        android.R.color.system_accent2_700 to 0xFF00513C.toInt(),
        android.R.color.system_accent2_800 to 0xFF003829.toInt(),
        android.R.color.system_accent2_900 to 0xFF002116.toInt(),
        android.R.color.system_accent2_1000 to 0xFF000000.toInt(),

        // --- Accent 3 Palette ---
        android.R.color.system_accent3_0 to 0xFFFFFFFF.toInt(),
        android.R.color.system_accent3_10 to 0xFFF9FDFF.toInt(),
        android.R.color.system_accent3_50 to 0xFFDBF5FF.toInt(),
        android.R.color.system_accent3_100 to 0xFFB2EBFF.toInt(),
        android.R.color.system_accent3_200 to 0xFF86D1E9.toInt(),
        android.R.color.system_accent3_300 to 0xFF6AB6CD.toInt(),
        android.R.color.system_accent3_400 to 0xFF4E9BB1.toInt(),
        android.R.color.system_accent3_500 to 0xFF2E8096.toInt(),
        android.R.color.system_accent3_600 to 0xFF00677D.toInt(),
        android.R.color.system_accent3_700 to 0xFF004E5F.toInt(),
        android.R.color.system_accent3_800 to 0xFF003642.toInt(),
        android.R.color.system_accent3_900 to 0xFF001F27.toInt(),
        android.R.color.system_accent3_1000 to 0xFF000000.toInt(),

        // --- Light Components ---
        android.R.color.system_primary_container_light to 0xFFDAE2FF.toInt(),
        android.R.color.system_on_primary_container_light to 0xFF001849.toInt(),
        android.R.color.system_primary_light to 0xFF495D92.toInt(),
        android.R.color.system_on_primary_light to 0xFFFFFFFF.toInt(),
        android.R.color.system_secondary_container_light to 0xFFDDE2F9.toInt(),
        android.R.color.system_on_secondary_container_light to 0xFF151B2C.toInt(),
        android.R.color.system_secondary_light to 0xFF585E71.toInt(),
        android.R.color.system_on_secondary_light to 0xFFFFFFFF.toInt(),
        android.R.color.system_tertiary_container_light to 0xFFFED6F9.toInt(),
        android.R.color.system_on_tertiary_container_light to 0xFF2B122B.toInt(),
        android.R.color.system_tertiary_light to 0xFF735471.toInt(),
        android.R.color.system_on_tertiary_light to 0xFFFFFFFF.toInt(),
        android.R.color.system_background_light to 0xFFFAF8FF.toInt(),
        android.R.color.system_on_background_light to 0xFF1A1B21.toInt(),
        android.R.color.system_surface_light to 0xFFFAF8FF.toInt(),
        android.R.color.system_on_surface_light to 0xFF1A1B21.toInt(),
        android.R.color.system_surface_container_low_light to 0xFFF4F3FA.toInt(),
        android.R.color.system_surface_container_lowest_light to 0xFFFFFFFF.toInt(),
        android.R.color.system_surface_container_light to 0xFFEEEDF4.toInt(),
        android.R.color.system_surface_container_high_light to 0xFFE8E7EF.toInt(),
        android.R.color.system_surface_container_highest_light to 0xFFE3E2E9.toInt(),
        android.R.color.system_surface_bright_light to 0xFFFAF8FF.toInt(),
        android.R.color.system_surface_dim_light to 0xFFDAD9E0.toInt(),
        android.R.color.system_surface_variant_light to 0xFFE1E2EC.toInt(),
        android.R.color.system_on_surface_variant_light to 0xFF45464F.toInt(),
        android.R.color.system_outline_light to 0xFF757780.toInt(),
        android.R.color.system_error_light to 0xFFBA1A1A.toInt(),
        android.R.color.system_on_error_light to 0xFFFFFFFF.toInt(),
        android.R.color.system_error_container_light to 0xFFFFDAD6.toInt(),
        android.R.color.system_on_error_container_light to 0xFF410002.toInt(),
        android.R.color.system_control_activated_light to 0xFFDAE2FF.toInt(),
        android.R.color.system_control_normal_light to 0xFF45464F.toInt(),
        android.R.color.system_control_highlight_light to 0x1F000000.toInt(),
        android.R.color.system_text_primary_inverse_light to 0xFFE3E2E9.toInt(),
        android.R.color.system_text_secondary_and_tertiary_inverse_light to 0xFFC5C6D0.toInt(),
        android.R.color.system_text_primary_inverse_disable_only_light to 0xFFE3E2E9.toInt(),
        android.R.color.system_text_secondary_and_tertiary_inverse_disabled_light to
            0xFFE3E2E9.toInt(),
        android.R.color.system_text_hint_inverse_light to 0xFFE3E2E9.toInt(),
        android.R.color.system_palette_key_color_primary_light to 0xFF6275AC.toInt(),
        android.R.color.system_palette_key_color_secondary_light to 0xFF71768B.toInt(),
        android.R.color.system_palette_key_color_tertiary_light to 0xFF8E6D8B.toInt(),
        android.R.color.system_palette_key_color_neutral_light to 0xFF76777D.toInt(),
        android.R.color.system_palette_key_color_neutral_variant_light to 0xFF767780.toInt(),

        // --- Dark Components ---
        android.R.color.system_primary_container_dark to 0xFF314578.toInt(),
        android.R.color.system_on_primary_container_dark to 0xFFDAE2FF.toInt(),
        android.R.color.system_primary_dark to 0xFFB2C5FF.toInt(),
        android.R.color.system_on_primary_dark to 0xFF182E60.toInt(),
        android.R.color.system_secondary_container_dark to 0xFF414659.toInt(),
        android.R.color.system_on_secondary_container_dark to 0xFFDDE2F9.toInt(),
        android.R.color.system_secondary_dark to 0xFFC0C6DD.toInt(),
        android.R.color.system_on_secondary_dark to 0xFF2A3042.toInt(),
        android.R.color.system_tertiary_container_dark to 0xFF5A3D59.toInt(),
        android.R.color.system_on_tertiary_container_dark to 0xFFFED6F9.toInt(),
        android.R.color.system_tertiary_dark to 0xFFE1BBDC.toInt(),
        android.R.color.system_on_tertiary_dark to 0xFF422741.toInt(),
        android.R.color.system_background_dark to 0xFF121318.toInt(),
        android.R.color.system_on_background_dark to 0xFFE3E2E9.toInt(),
        android.R.color.system_surface_dark to 0xFF121318.toInt(),
        android.R.color.system_on_surface_dark to 0xFFE3E2E9.toInt(),
        android.R.color.system_surface_container_low_dark to 0xFF1A1B21.toInt(),
        android.R.color.system_surface_container_lowest_dark to 0xFF0D0E13.toInt(),
        android.R.color.system_surface_container_dark to 0xFF1E1F25.toInt(),
        android.R.color.system_surface_container_high_dark to 0xFF292A2F.toInt(),
        android.R.color.system_surface_container_highest_dark to 0xFF33343A.toInt(),
        android.R.color.system_surface_bright_dark to 0xFF38393F.toInt(),
        android.R.color.system_surface_dim_dark to 0xFF121318.toInt(),
        android.R.color.system_surface_variant_dark to 0xFF45464F.toInt(),
        android.R.color.system_on_surface_variant_dark to 0xFFC5C6D0.toInt(),
        android.R.color.system_outline_dark to 0xFF8F909A.toInt(),
        android.R.color.system_error_dark to 0xFFFFB4AB.toInt(),
        android.R.color.system_on_error_dark to 0xFF690005.toInt(),
        android.R.color.system_error_container_dark to 0xFF93000A.toInt(),
        android.R.color.system_on_error_container_dark to 0xFFFFDAD6.toInt(),
        android.R.color.system_control_activated_dark to 0xFF314578.toInt(),
        android.R.color.system_control_normal_dark to 0xFFC5C6D0.toInt(),
        android.R.color.system_control_highlight_dark to 0x33FFFFFF.toInt(),
        android.R.color.system_text_primary_inverse_dark to 0xFF1A1B21.toInt(),
        android.R.color.system_text_secondary_and_tertiary_inverse_dark to 0xFF45464F.toInt(),
        android.R.color.system_text_primary_inverse_disable_only_dark to 0xFF1A1B21.toInt(),
        android.R.color.system_text_secondary_and_tertiary_inverse_disabled_dark to
            0xFF1A1B21.toInt(),
        android.R.color.system_text_hint_inverse_dark to 0xFF1A1B21.toInt(),
        android.R.color.system_palette_key_color_primary_dark to 0xFF6275AC.toInt(),
        android.R.color.system_palette_key_color_secondary_dark to 0xFF71768B.toInt(),
        android.R.color.system_palette_key_color_tertiary_dark to 0xFF8E6D8B.toInt(),
        android.R.color.system_palette_key_color_neutral_dark to 0xFF76777D.toInt(),
        android.R.color.system_palette_key_color_neutral_variant_dark to 0xFF767780.toInt(),

        // --- Fixed Variants ---
        android.R.color.system_primary_fixed to 0xFFDAE2FF.toInt(),
        android.R.color.system_primary_fixed_dim to 0xFFB2C5FF.toInt(),
        android.R.color.system_on_primary_fixed to 0xFF001849.toInt(),
        android.R.color.system_on_primary_fixed_variant to 0xFF314578.toInt(),
        android.R.color.system_secondary_fixed to 0xFFDDE2F9.toInt(),
        android.R.color.system_secondary_fixed_dim to 0xFFC0C6DD.toInt(),
        android.R.color.system_on_secondary_fixed to 0xFF151B2C.toInt(),
        android.R.color.system_on_secondary_fixed_variant to 0xFF414659.toInt(),
        android.R.color.system_tertiary_fixed to 0xFFFED6F9.toInt(),
        android.R.color.system_tertiary_fixed_dim to 0xFFE1BBDC.toInt(),
        android.R.color.system_on_tertiary_fixed to 0xFF2B122B.toInt(),
        android.R.color.system_on_tertiary_fixed_variant to 0xFF5A3D59.toInt(),
        android.R.color.system_outline_variant_light to 0xFFC5C6D0.toInt(),
        android.R.color.system_outline_variant_dark to 0xFF45464F.toInt(),
        android.R.color.system_surface_disabled to 0x42FAF8FF.toInt(),
        android.R.color.system_on_surface_disabled to 0x421A1B21.toInt(),
        android.R.color.system_outline_disabled to 0x42757780.toInt(),

        // --- Error Palette ---
        android.R.color.system_error_0 to 0xFFFFFFFF.toInt(),
        android.R.color.system_error_10 to 0xFFFFFBF9.toInt(),
        android.R.color.system_error_50 to 0xFFFCEEEE.toInt(),
        android.R.color.system_error_100 to 0xFFF9DEDC.toInt(),
        android.R.color.system_error_200 to 0xFFF2B8B5.toInt(),
        android.R.color.system_error_300 to 0xFFEC928E.toInt(),
        android.R.color.system_error_400 to 0xFFE46962.toInt(),
        android.R.color.system_error_500 to 0xFFDC362E.toInt(),
        android.R.color.system_error_600 to 0xFFB3261E.toInt(),
        android.R.color.system_error_700 to 0xFF8C1D18.toInt(),
        android.R.color.system_error_800 to 0xFF601410.toInt(),
        android.R.color.system_error_900 to 0xFF410E0B.toInt(),
        android.R.color.system_error_1000 to 0xFF000000.toInt(),
    )
