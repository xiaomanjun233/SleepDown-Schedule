package com.xiaomanjun.sleepdownschedule.model.festive

import java.time.LocalDate

/** User consent state governing whether the app may ever contact the festive theme repository. */
enum class FestiveConsentState(val wireValue: String) {
    UNDECIDED("undecided"),
    ACCEPTED("accepted"),
    DECLINED("declined");

    companion object {
        fun fromWire(raw: String?): FestiveConsentState =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: UNDECIDED
    }
}

data class FestiveThemeSettings(
    val consentState: FestiveConsentState = FestiveConsentState.UNDECIDED,
    val enabled: Boolean = false,
    val particlesEnabled: Boolean = true,
) {
    /** Hard network gate: zero HTTP requests are permitted unless the user explicitly accepted and enabled. */
    val isNetworkAllowed: Boolean
        get() = consentState == FestiveConsentState.ACCEPTED && enabled
}

data class FestiveHolidayIndex(
    val protocolVersion: Int,
    val revision: Long,
    val refreshIntervalHours: Int,
    val holidays: List<FestiveHolidaySummary>,
)

data class FestiveHolidaySummary(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    val version: Int,
    val path: String,
    val sha256: String?,
    val priority: Int,
    val schedule: FestiveDateSchedule,
)

sealed interface FestiveDateSchedule {
    data class SolarRange(
        val startMonth: Int,
        val startDay: Int,
        val endMonth: Int,
        val endDay: Int,
    ) : FestiveDateSchedule

    data class LunarRange(
        val startMonth: Int,
        val startDay: Int,
        val endMonth: Int,
        val endDay: Int,
        val overrides: Map<Int, Pair<LocalDate, LocalDate>> = emptyMap(),
    ) : FestiveDateSchedule

    data class ExactDates(
        val dates: Set<LocalDate>,
    ) : FestiveDateSchedule
}

data class FestiveVectorLayer(
    val pathData: String,
    val fillLightArgb: Int? = null,
    val fillEndLightArgb: Int? = null,
    val fillDarkArgb: Int? = null,
    val fillEndDarkArgb: Int? = null,
    val gradientAngleDeg: Float = 90f,
    val strokeLightArgb: Int? = null,
    val strokeDarkArgb: Int? = null,
    val strokeWidth: Float = 0f,
    val alpha: Float = 1f,
)

data class FestiveVectorGraphic(
    val viewBoxWidth: Float,
    val viewBoxHeight: Float,
    val layers: List<FestiveVectorLayer>,
)

sealed interface FestiveCornerOrnamentSpec {
    val widthDp: Float
    val heightDp: Float
    val offsetXDp: Float
    val offsetYDp: Float
    val rotationDeg: Float

    data class Image(
        val asset: String,
        val sha256: String?,
        override val widthDp: Float,
        override val heightDp: Float,
        override val offsetXDp: Float,
        override val offsetYDp: Float,
        override val rotationDeg: Float,
    ) : FestiveCornerOrnamentSpec

    data class Vector(
        val graphic: FestiveVectorGraphic,
        override val widthDp: Float,
        override val heightDp: Float,
        override val offsetXDp: Float,
        override val offsetYDp: Float,
        override val rotationDeg: Float,
    ) : FestiveCornerOrnamentSpec
}

data class FestiveDockAccentSpec(
    val asset: String,
    val sha256: String?,
    val anchorXRatio: Float,
    val widthDp: Float,
    val heightDp: Float,
    val offsetYDp: Float,
    val rotationDeg: Float,
    val flipX: Boolean = false,
)

data class FestiveDockRimSpec(
    val heightDp: Float,
    val overhangTopDp: Float,
    val insetHorizontalDp: Float,
    val graphic: FestiveVectorGraphic,
)

sealed interface FestiveDockTrimSpec {
    data class Composed(
        val rim: FestiveDockRimSpec,
        val accents: List<FestiveDockAccentSpec>,
    ) : FestiveDockTrimSpec

    data class VectorOnly(
        val rim: FestiveDockRimSpec,
    ) : FestiveDockTrimSpec
}

sealed interface FestivePlusTrimSpec {
    val overhangTopDp: Float
    val offsetXDp: Float
    val rotationDeg: Float

    data class Image(
        val asset: String,
        val sha256: String?,
        val widthDp: Float,
        val heightDp: Float,
        override val overhangTopDp: Float,
        override val offsetXDp: Float,
        override val rotationDeg: Float,
    ) : FestivePlusTrimSpec

    data class Vector(
        val heightDp: Float,
        val insetHorizontalDp: Float,
        val graphic: FestiveVectorGraphic,
        override val overhangTopDp: Float,
        override val offsetXDp: Float = 0f,
        override val rotationDeg: Float = 0f,
    ) : FestivePlusTrimSpec
}

enum class FestiveParticlePreset(val wireValue: String) {
    SNOWFLAKE("snowflake"),
    PETAL("petal"),
    LANTERN("lantern"),
    LEAF("leaf"),
    MAPLE("maple"),
    OSMANTHUS("osmanthus"),
    STAR("star"),
    CONFETTI("confetti"),
    DOT("dot");

    companion object {
        fun fromWire(raw: String?): FestiveParticlePreset =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: DOT
    }
}

enum class FestiveParticleDirection(val wireValue: String) {
    FALL("fall"),
    RISE("rise"),
    DRIFT("drift");

    companion object {
        fun fromWire(raw: String?): FestiveParticleDirection =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: FALL
    }
}

data class FestiveParticleSpec(
    val preset: FestiveParticlePreset,
    val count: Int,
    val direction: FestiveParticleDirection,
    val minSizeDp: Float,
    val maxSizeDp: Float,
    val minSpeedDpPerSec: Float,
    val maxSpeedDpPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFrequencyHz: Float,
    val minAlphaLight: Float,
    val maxAlphaLight: Float,
    val minAlphaDark: Float,
    val maxAlphaDark: Float,
    val colorsLightArgb: List<Int>,
    val colorsDarkArgb: List<Int>,
)

data class FestiveThemePack(
    val protocolVersion: Int,
    val id: String,
    val version: Int,
    val nameZh: String,
    val nameEn: String,
    val accentLightArgb: Int? = null,
    val accentDarkArgb: Int? = null,
    val assistantCorner: FestiveCornerOrnamentSpec? = null,
    val dockTopTrim: FestiveDockTrimSpec? = null,
    val dockPlusTrim: FestivePlusTrimSpec? = null,
    val particles: FestiveParticleSpec? = null,
) {
    fun referencedAssets(): List<Pair<String, String?>> {
        val result = LinkedHashMap<String, String?>()
        (assistantCorner as? FestiveCornerOrnamentSpec.Image)?.let { result[it.asset] = it.sha256 }
        (dockTopTrim as? FestiveDockTrimSpec.Composed)?.accents?.forEach { result[it.asset] = it.sha256 }
        (dockPlusTrim as? FestivePlusTrimSpec.Image)?.let { result[it.asset] = it.sha256 }
        return result.entries.map { it.key to it.value }
    }
}

data class ActiveFestiveTheme(
    val pack: FestiveThemePack,
    /** Absolute local file paths for downloaded WebP assets keyed by relative asset path. */
    val assetFiles: Map<String, String>,
    val particlesEnabled: Boolean,
)

data class FestiveThemeStatus(
    val activeHolidayNameZh: String? = null,
    val activeHolidayNameEn: String? = null,
    val nextHolidayNameZh: String? = null,
    val nextHolidayNameEn: String? = null,
    val syncing: Boolean = false,
)
