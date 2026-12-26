package com.yaz.contacts.screenshot

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamiccolor.ColorSpec.SpecVersion
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.DynamicScheme.Platform
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeCmf

/*
 * The phone's own schemes, as Android 17 builds them from the wallpaper: SystemUI's monet ColorScheme with
 * SpecVersion.SPEC_2026 on the phone platform, contrast 0, by MaterialKolor's port of Material's color utilities, each
 * role handed to Compose's ColorScheme as dynamicDarkColorScheme hands the system's roles. The two the pictures draw.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/PhoneSchemes.kt#Scheme2026DarkSeedDay
 * not ported: ThemeStyle, validStyles, fetchThemeStyleFromSetting, maybeFallbackSpecVersion, allSchemes, NamedScheme,
 * SchemeMonochromeNight, primaryContainer (point 39)
 */

/** monet's fallback seed, for a transparent seed or one too grey to colour a scheme. */
private const val GOOGLE_BLUE = 0xFF1b6ef3.toInt()

/**
 * monet's ColorScheme constructor: the seed kept unless transparent or under 5 of chroma (GOOGLE_BLUE then), then
 * Material's CMF scheme built on its HCT.
 * https://raw.githubusercontent.com/GrapheneOS/platform_frameworks_libs_systemui/17/monet/src/com/android/systemui/monet/ColorScheme.java#ColorScheme
 */
internal class PhoneColorScheme(
    seed: Int,
    isDark: Boolean,
    contrastLevel: Double = 0.0,
    specVersion: SpecVersion = SpecVersion.SPEC_2026,
    platform: Platform = Platform.PHONE
) {
    val mMaterialScheme: DynamicScheme

    init {
        val proposedSeedHct = Hct.fromInt(seed)
        val seedHcts = listOf(Hct.fromInt(if (seed == 0 || proposedSeedHct.chroma < 5) GOOGLE_BLUE else seed))
        mMaterialScheme = SchemeCmf(seedHcts, isDark, contrastLevel, specVersion, platform)
    }

    /** The scheme as Compose's ColorScheme, role by role. */
    val colorScheme: ColorScheme get() = mMaterialScheme.toColorScheme()
}

/** Each role of [this] scheme in Compose's ColorScheme of the same name. */
internal fun DynamicScheme.toColorScheme(): ColorScheme {
    fun c(argb: Int) = Color(argb)
    // Every role given, so the builder's own defaults (light or dark) never show.
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer),
        onPrimaryContainer = c(onPrimaryContainer), inversePrimary = c(inversePrimary),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer),
        onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer),
        onTertiaryContainer = c(onTertiaryContainer),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(surfaceTint),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
        error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
        outline = c(outline), outlineVariant = c(outlineVariant), scrim = c(scrim),
        surfaceBright = c(surfaceBright), surfaceContainer = c(surfaceContainer),
        surfaceContainerHigh = c(surfaceContainerHigh), surfaceContainerHighest = c(surfaceContainerHighest),
        surfaceContainerLow = c(surfaceContainerLow), surfaceContainerLowest = c(surfaceContainerLowest),
        surfaceDim = c(surfaceDim),
        primaryFixed = c(primaryFixed), primaryFixedDim = c(primaryFixedDim), onPrimaryFixed = c(onPrimaryFixed),
        onPrimaryFixedVariant = c(onPrimaryFixedVariant),
        secondaryFixed = c(secondaryFixed), secondaryFixedDim = c(secondaryFixedDim), onSecondaryFixed = c(onSecondaryFixed),
        onSecondaryFixedVariant = c(onSecondaryFixedVariant),
        tertiaryFixed = c(tertiaryFixed), tertiaryFixedDim = c(tertiaryFixedDim), onTertiaryFixed = c(onTertiaryFixed),
        onTertiaryFixedVariant = c(onTertiaryFixedVariant)
    )
}

/** A wallpaper's seed: a pale yellow (tone 85) and a navy (tone 25). */
internal enum class Seed(val hue: Double, val chroma: Double, val tone: Double) {
    LIGHT(95.0, 40.0, 85.0),
    DARK(265.0, 40.0, 25.0);

    val argb: Int get() = Hct.from(hue, chroma, tone).toInt()
}

/** The two schemes the pictures draw: the light seed by night, the dark seed by day (CMF, where SPEC_2026 holds). */
internal val Scheme2026LightSeedNight: ColorScheme get() = PhoneColorScheme(Seed.LIGHT.argb, true).colorScheme
internal val Scheme2026DarkSeedDay: ColorScheme get() = PhoneColorScheme(Seed.DARK.argb, false).colorScheme
