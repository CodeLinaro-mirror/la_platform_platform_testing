package platform.test.screenshot

/**
 * The emulations specs for all 8 permutations of:
 * - phone or tablet.
 * - dark of light mode.
 * - portrait or landscape.
 */
val DeviceEmulationSpec.Companion.PhoneAndTabletFull
    get() = PhoneAndTabletFullSpec

/** The configuration to verify features on desktop. */
val DeviceEmulationSpec.Companion.DesktopMinimal
    get() =
        DeviceEmulationSpec.forDisplays(Displays.Desktop, isDarkTheme = true, isLandscape = true)

private val PhoneAndTabletFullSpec =
    DeviceEmulationSpec.forDisplays(Displays.Phone, Displays.Tablet)

/**
 * The emulations specs of:
 * - phone + light mode + portrait.
 * - phone + light mode + landscape.
 * - tablet + dark mode + portrait.
 *
 * This allows to test the most important permutations of a screen/layout with only 3
 * configurations.
 */
val DeviceEmulationSpec.Companion.PhoneAndTabletMinimal
    get() = PhoneAndTabletMinimalSpec

private val PhoneAndTabletMinimalSpec =
    DeviceEmulationSpec.forDisplays(Displays.Phone, isDarkTheme = false) +
        DeviceEmulationSpec.forDisplays(Displays.Tablet, isDarkTheme = true, isLandscape = false)

val DeviceEmulationSpec.Companion.externalDisplaysMinimal
    get() = externalDisplaysMinimalSpec

private val externalDisplaysMinimalSpec: List<DeviceEmulationSpec> =
    DeviceEmulationSpec.forDisplays(
        Displays.External480p,
        Displays.External720p,
        Displays.External1080p,
        Displays.External4k,
        isDarkTheme = false,
        isLandscape = true,
    )

object Displays {
    val Phone = DisplaySpec("phone", naturalWidth = 1440, naturalHeight = 3120, densityDpi = 560)

    val Tablet = DisplaySpec("tablet", naturalWidth = 2560, naturalHeight = 1600, densityDpi = 320)

    val FoldableOuter =
        DisplaySpec("foldable_outer", naturalWidth = 1080, naturalHeight = 2092, densityDpi = 420)

    val FoldableInner =
        DisplaySpec("foldable_inner", naturalWidth = 2208, naturalHeight = 1840, densityDpi = 420)

    val TallerFoldableOuter =
        DisplaySpec(
            "taller_foldable_outer",
            naturalWidth = 1080,
            naturalHeight = 2424,
            densityDpi = 395,
        )

    val TallerFoldableInner =
        DisplaySpec(
            "taller_foldable_inner",
            naturalWidth = 2076,
            naturalHeight = 2152,
            densityDpi = 360,
        )

    val External480p =
        DisplaySpec("external480p", naturalWidth = 720, naturalHeight = 480, densityDpi = 142)

    val External720p =
        DisplaySpec("external720p", naturalWidth = 1280, naturalHeight = 720, densityDpi = 213)

    val External1080p =
        DisplaySpec("external1080p", naturalWidth = 1920, naturalHeight = 1080, densityDpi = 320)

    val External1080p88dpi =
        DisplaySpec(
            "external1080p88dpi",
            naturalWidth = 1920,
            naturalHeight = 1080,
            densityDpi = 88,
        )

    val External1080p111dpi =
        DisplaySpec(
            "external1080p111dpi",
            naturalWidth = 1920,
            naturalHeight = 1080,
            densityDpi = 111,
        )

    val External1080p120dpi =
        DisplaySpec(
            "external1080p120dpi",
            naturalWidth = 1920,
            naturalHeight = 1080,
            densityDpi = 120,
        )

    val External4k =
        DisplaySpec("external4k", naturalWidth = 3840, naturalHeight = 2160, densityDpi = 320)

    val Desktop =
        DisplaySpec("desktop", naturalWidth = 1920, naturalHeight = 1080, densityDpi = 320)

    val Desktop160dpi =
        DisplaySpec("desktop160dpi", naturalWidth = 1920, naturalHeight = 1080, densityDpi = 160)
}
