package com.xiaomanjun.sleepdownschedule.feature.home.personalization

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidPanel
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.WeekCardContentLayout
import com.xiaomanjun.sleepdownschedule.WeekCardTextAlignment
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidControlSlider
import com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidMenuButton
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardMode
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCourseCardMode
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.pageVerticalScroll
import com.xiaomanjun.sleepdownschedule.core.ui.layout.weekCardHeightScaleFromSlider
import com.xiaomanjun.sleepdownschedule.core.ui.layout.weekCardHeightSliderFromScale
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardAlphaSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardColorChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardColoredTextChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardFontSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardGaussianBlurChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardGlassChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardOutlineLightChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardRefractionSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeNativeCardBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeNativeCardTintSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperBrightnessSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperContentChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekCornerSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekHeightSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekLayoutChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekLocationChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekTeacherChange
import com.xiaomanjun.sleepdownschedule.core.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.core.wallpaper.wallpaperBlurDp
import com.xiaomanjun.sleepdownschedule.courseCardBlurMaximum
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.FlatCourseCardMinimumAlpha
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassDialogSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalCourseCardPalette
import com.xiaomanjun.sleepdownschedule.glass.ui.glassUsesLightStyle
import com.xiaomanjun.sleepdownschedule.model.DefaultCourseCardPalette
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.MulticolorCourseCardArgb
import com.xiaomanjun.sleepdownschedule.model.decodeCourseCardPalette
import com.xiaomanjun.sleepdownschedule.model.effectiveWeekCardTextAlignment
import com.xiaomanjun.sleepdownschedule.model.encodeCourseCardPalette
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidControlToggle
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Owns the course color picker modal's transient editing state. */
@Stable
internal class PersonalizeColorEditorState {
    var visible by mutableStateOf(false)
        private set
    var mode by mutableStateOf(CourseCardColorMode.SOLID)
        private set
    var stage by mutableStateOf(CourseColorDialogStage.Picker)
    var colors by mutableStateOf(listOf(0xFFD6E9FFL))
        private set
    var selectedIndex by mutableIntStateOf(0)

    fun open(
        colorMode: CourseCardColorMode,
        config: ScheduleConfigEntity,
        inheritedPalette: List<Long>,
    ) {
        val seed = config.cardColorArgb
            .takeUnless { it == MulticolorCourseCardArgb }
            ?: 0xFFD6E9FFL
        val initial = when (colorMode) {
            CourseCardColorMode.SOLID,
            CourseCardColorMode.GRADIENT -> listOf(seed)
            CourseCardColorMode.COLORFUL -> {
                val configured = decodeCourseCardPalette(config.courseCardPalette)
                    .ifEmpty { inheritedPalette }
                    .ifEmpty { DefaultCourseCardPalette }
                    .take(4)
                buildList {
                    addAll(configured)
                    DefaultCourseCardPalette.forEach { fallback ->
                        if (size < 4 && fallback !in this) add(fallback)
                    }
                }.take(4)
            }
        }
        mode = colorMode
        stage = CourseColorDialogStage.Picker
        colors = initial
        selectedIndex = 0
        visible = true
    }

    fun updateColor(index: Int, color: Long) {
        val next = colors.toMutableList()
        while (next.size <= index) {
            next += DefaultCourseCardPalette[next.size % DefaultCourseCardPalette.size]
        }
        next[index] = color and 0xFFFFFFFFL
        colors = next
    }

    fun dismiss() {
        visible = false
    }

    fun commit(
        config: ScheduleConfigEntity,
        onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
    ) {
        val primary = colors.firstOrNull() ?: 0xFFD6E9FFL
        val candidate = when (mode) {
            CourseCardColorMode.SOLID,
            CourseCardColorMode.GRADIENT -> config.copy(
                cardColorArgb = primary,
                courseCardColorMode = mode
            )
            CourseCardColorMode.COLORFUL -> config.copy(
                cardColorArgb = primary,
                courseCardColorMode = CourseCardColorMode.COLORFUL,
                courseCardPalette = encodeCourseCardPalette(colors)
            )
        }
        onUpdateConfig(PersonalizeCardColorChange, candidate)
        visible = false
    }
}

/** Owns slider touch lock (disables panel scroll while dragging) and bridges live preview visibility. */
@Stable
internal class PersonalizeSliderTouchOwner {
    var activeTouchSliderKey by mutableStateOf<String?>(null)
        private set

    val scrollEnabled: Boolean
        get() = activeTouchSliderKey == null

    fun onTouchActiveChange(key: String, active: Boolean) {
        activeTouchSliderKey = resolveActivePersonalizationSlider(
            currentKey = activeTouchSliderKey,
            eventKey = key,
            active = active
        )
    }
}

@Immutable
private data class PersonalizePreviewChannel(
    val sliderKey: String?,
    val progress: Float,
    val onPreviewActiveChange: (String, Boolean) -> Unit,
    val onTouchActiveChange: (String, Boolean) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalizePanel(
    modifier: Modifier = Modifier,
    drawSurface: Boolean = true,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    mode: HomeMode,
    weekCardHeightScale: Float,
    weekCardHeightScaleFloor: Float,
    onWeekCardHeightScale: (Float) -> Unit,
    onWeekCardHeightScalePreview: (Float) -> Unit,
    onPickWallpaper: () -> Unit,
    onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
    onPreviewConfig: (String, ScheduleConfigEntity) -> Unit,
    previewSliderKey: String?,
    previewProgress: Float,
    onSliderPreviewActiveChange: (String, Boolean) -> Unit
) {
    val nativeMaterialMode = LocalNativeCourseCardMode.current
    val nativeVisualMode = LocalNativeCourseCardRenderer.current != null
    val inheritedCoursePalette = LocalCourseCardPalette.current
    val colorEditor = remember { PersonalizeColorEditorState() }
    val touchOwner = remember { PersonalizeSliderTouchOwner() }
    val previewChannel = PersonalizePreviewChannel(
        sliderKey = previewSliderKey,
        progress = previewProgress,
        onPreviewActiveChange = onSliderPreviewActiveChange,
        onTouchActiveChange = touchOwner::onTouchActiveChange,
    )
    val scrollState = rememberScrollState()
    val contentModifier = Modifier
        .fillMaxSize()
        .pageVerticalScroll(scrollState, enabled = touchOwner.scrollEnabled)
    val panelTextColor = personalizePanelForegroundColor(config)
    // In-panel buttons, toggles, and sliders sample the panel's own frosted layer instead of
    // punching through to the raw scene behind it; root-scaffold popups keep the outer backdrop.
    val controlBackdrop = com.xiaomanjun.sleepdownschedule.glass.ui.LocalOverlaySurfaceBackdrop.current ?: backdrop

    val panelBody: @Composable () -> Unit = {
        CompositionLocalProvider(LocalContentColor provides panelTextColor) {
            Column(
                modifier = contentModifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PersonalizeWallpaperSection(
                    config = config,
                    backdrop = controlBackdrop,
                    preview = previewChannel,
                    onPickWallpaper = onPickWallpaper,
                    onUpdateConfig = onUpdateConfig,
                    onPreviewConfig = onPreviewConfig,
                )
                PersonalizeSectionCard(previewProgress = previewProgress) {
                    PersonalizeSizeAndTypographyGroup(
                        mode = mode,
                        config = config,
                        backdrop = controlBackdrop,
                        preview = previewChannel,
                        weekCardHeightScale = weekCardHeightScale,
                        weekCardHeightScaleFloor = weekCardHeightScaleFloor,
                        onWeekCardHeightScale = onWeekCardHeightScale,
                        onWeekCardHeightScalePreview = onWeekCardHeightScalePreview,
                        onUpdateConfig = onUpdateConfig,
                        onPreviewConfig = onPreviewConfig,
                    )
                    PersonalizeSectionDivider(previewSliderKey, previewProgress)
                    PersonalizeContentGroup(
                        mode = mode,
                        config = config,
                        controlBackdrop = controlBackdrop,
                        popupBackdrop = backdrop,
                        preview = previewChannel,
                        onUpdateConfig = onUpdateConfig,
                    )
                    PersonalizeSectionDivider(previewSliderKey, previewProgress)
                    PersonalizeColorGroup(
                        config = config,
                        backdrop = controlBackdrop,
                        preview = previewChannel,
                        onUpdateConfig = onUpdateConfig,
                        onOpenColorEditor = { colorMode ->
                            colorEditor.open(colorMode, config, inheritedCoursePalette)
                        },
                    )
                    PersonalizeSectionDivider(previewSliderKey, previewProgress)
                    PersonalizeMaterialGroup(
                        config = config,
                        backdrop = controlBackdrop,
                        preview = previewChannel,
                        nativeMaterialMode = nativeMaterialMode,
                        nativeVisualMode = nativeVisualMode,
                        onUpdateConfig = onUpdateConfig,
                        onPreviewConfig = onPreviewConfig,
                    )
                }
            }
        }
    }

    if (!drawSurface) {
        Box(modifier = modifier) { panelBody() }
    } else if (backdrop != null) {
        val lightGlass = glassUsesLightStyle(config)
        LiquidPanel(
            backdrop = backdrop,
            modifier = modifier,
            surfaceColor = LiquidChrome.overlayTint(!lightGlass),
            darkOverride = !lightGlass
        ) { panelBody() }
    } else {
        GlassDialogSurface(
            backdrop = null,
            config = config,
            modifier = modifier
        ) { panelBody() }
    }

    CourseColorEditorDialog(
        show = colorEditor.visible,
        stage = colorEditor.stage,
        mode = colorEditor.mode,
        colors = colorEditor.colors,
        selectedIndex = colorEditor.selectedIndex,
        backdrop = null,
        config = config,
        onDismiss = colorEditor::dismiss,
        onStageChange = { colorEditor.stage = it },
        onSelectedIndexChange = { colorEditor.selectedIndex = it },
        onColorChange = colorEditor::updateColor,
        onConfirm = { colorEditor.commit(config, onUpdateConfig) }
    )
}

@Composable
private fun PersonalizeSectionCard(
    previewProgress: Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                ComposeColor.Black.copy(
                    alpha = 0.10f * (1f - previewProgress.coerceIn(0f, 1f))
                ),
                shape = RoundedRectangle(18.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

@Composable
private fun PersonalizeSectionDivider(
    previewSliderKey: String?,
    previewProgress: Float,
) {
    HorizontalDivider(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .personalizePreviewVisibility(previewSliderKey, previewProgress),
        thickness = 1.dp,
        color = LocalContentColor.current.copy(alpha = 0.14f)
    )
}

@Composable
private fun PersonalizeGroupTitle(
    title: String,
    previewSliderKey: String?,
    previewProgress: Float,
    section: Boolean = false,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = if (section) 2.dp else 6.dp, bottom = 2.dp)
            .personalizePreviewVisibility(previewSliderKey, previewProgress),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (section) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun PersonalizeWallpaperSection(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    preview: PersonalizePreviewChannel,
    onPickWallpaper: () -> Unit,
    onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
    onPreviewConfig: (String, ScheduleConfigEntity) -> Unit,
) {
    val resources = LocalContext.current.resources
    PersonalizeSectionCard(previewProgress = preview.progress) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .personalizePreviewVisibility(preview.sliderKey, preview.progress),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.personalize_wallpaper_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                LiquidMenuButton(
                    backdrop,
                    stringResource(R.string.personalize_choose_wallpaper),
                    onClick = onPickWallpaper,
                    textColorOverride = ComposeColor.White,
                    surfaceColorOverride = controlAccentColor(ComposeColor(0xFF0A84FF)).copy(alpha = 0.72f)
                )
                if (config.wallpaperUri != null) {
                    LiquidMenuButton(
                        backdrop,
                        stringResource(R.string.personalize_clear),
                        onClick = {
                            onUpdateConfig(
                                PersonalizeWallpaperContentChange,
                                config.copy(
                                    wallpaperUri = null,
                                    wallpaperPortraitCenterX = 0.5f,
                                    wallpaperPortraitCenterY = 0.5f,
                                    wallpaperPortraitScale = 1f,
                                    wallpaperLandscapeCenterX = 0.5f,
                                    wallpaperLandscapeCenterY = 0.5f,
                                    wallpaperLandscapeScale = 1f,
                                    wallpaperSourceWidth = null,
                                    wallpaperSourceHeight = null,
                                    homeTextLight = false
                                )
                            )
                        },
                        textColorOverride = ComposeColor.White,
                        surfaceColorOverride = ComposeColor(0xFFFF453A).copy(alpha = 0.66f)
                    )
                }
            }
        }
        WallpaperBlurControl(
            modifier = Modifier,
            blurDp = config.wallpaperBlur,
            backdrop = backdrop,
            onCommit = { percent ->
                onUpdateConfig(
                    PersonalizeWallpaperBlurSlider,
                    config.copy(wallpaperBlur = wallpaperBlurDp(percent))
                )
            },
            onPreviewValueChange = { percent ->
                onPreviewConfig(
                    PersonalizeWallpaperBlurSlider,
                    config.copy(wallpaperBlur = wallpaperBlurDp(percent))
                )
            },
            previewSliderKey = preview.sliderKey,
            previewProgress = preview.progress,
            onSliderPreviewActiveChange = preview.onPreviewActiveChange,
            onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeWallpaperBlurSlider, it) }
        )
        PersonalizeValueSlider(
            sliderKey = PersonalizeWallpaperBrightnessSlider,
            modifier = Modifier,
            value = config.wallpaperBrightness.coerceIn(0.35f, 1f),
            valueRange = 0.35f..1f,
            backdrop = backdrop,
            label = { resources.getString(R.string.personalize_wallpaper_brightness, (it * 100).toInt()) },
            onCommit = {
                onUpdateConfig(
                    PersonalizeWallpaperBrightnessSlider,
                    config.copy(wallpaperBrightness = it)
                )
            },
            onPreviewValueChange = {
                onPreviewConfig(
                    PersonalizeWallpaperBrightnessSlider,
                    config.copy(wallpaperBrightness = it)
                )
            },
            previewSliderKey = preview.sliderKey,
            previewProgress = preview.progress,
            onSliderPreviewActiveChange = preview.onPreviewActiveChange,
            snapValue = 1f,
            onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeWallpaperBrightnessSlider, it) }
        )
    }
}

@Composable
private fun PersonalizeSizeAndTypographyGroup(
    mode: HomeMode,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    preview: PersonalizePreviewChannel,
    weekCardHeightScale: Float,
    weekCardHeightScaleFloor: Float,
    onWeekCardHeightScale: (Float) -> Unit,
    onWeekCardHeightScalePreview: (Float) -> Unit,
    onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
    onPreviewConfig: (String, ScheduleConfigEntity) -> Unit,
) {
    val resources = LocalContext.current.resources
    PersonalizeGroupTitle(stringResource(R.string.personalize_group_size_typography), preview.sliderKey, preview.progress)
    if (mode == HomeMode.Week) {
        Text(
            text = stringResource(R.string.personalize_week_row_height),
            modifier = Modifier
                .fillMaxWidth()
                .personalizePreviewVisibility(preview.sliderKey, preview.progress),
            style = MaterialTheme.typography.bodyMedium
        )
        Column(
            modifier = Modifier.personalizePreviewVisibility(
                preview.sliderKey,
                preview.progress,
                PersonalizeWeekHeightSlider
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Box {
                LiquidControlSlider(
                    value = weekCardHeightSliderFromScale(
                        scale = weekCardHeightScale,
                        minimumScale = weekCardHeightScaleFloor
                    ),
                    compactThumb = true,
                    onValueChange = {
                        onWeekCardHeightScale(
                            weekCardHeightScaleFromSlider(
                                progress = it,
                                minimumScale = weekCardHeightScaleFloor
                            )
                        )
                    },
                    valueRange = 0f..1f,
                    backdrop = backdrop,
                    onLiveValueChange = {
                        onWeekCardHeightScalePreview(
                            weekCardHeightScaleFromSlider(
                                progress = it,
                                minimumScale = weekCardHeightScaleFloor
                            )
                        )
                    },
                    snapValue = 0.5f,
                    onSliderTouchActiveChange = { active ->
                        preview.onTouchActiveChange(PersonalizeWeekHeightSlider, active)
                        preview.onPreviewActiveChange(PersonalizeWeekHeightSlider, active)
                    }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-2).dp)
            ) {
                Text(stringResource(R.string.personalize_compact), modifier = Modifier.align(Alignment.CenterStart), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.personalize_adaptive), modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.personalize_spacious), modifier = Modifier.align(Alignment.CenterEnd), style = MaterialTheme.typography.bodySmall)
            }
        }
        PersonalizeValueSlider(
            sliderKey = PersonalizeWeekCornerSlider,
            modifier = Modifier,
            value = config.weekCardCornerProgress.coerceIn(0f, 1f),
            valueRange = 0f..1f,
            backdrop = backdrop,
            label = { resources.getString(R.string.personalize_card_corner) },
            onCommit = {
                onUpdateConfig(
                    PersonalizeWeekCornerSlider,
                    config.copy(weekCardCornerProgress = it)
                )
            },
            onPreviewValueChange = {
                onPreviewConfig(
                    PersonalizeWeekCornerSlider,
                    config.copy(weekCardCornerProgress = it)
                )
            },
            previewSliderKey = preview.sliderKey,
            previewProgress = preview.progress,
            onSliderPreviewActiveChange = preview.onPreviewActiveChange,
            snapValue = 0.5f,
            onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeWeekCornerSlider, it) }
        )
    }
    PersonalizeValueSlider(
        sliderKey = PersonalizeCardFontSlider,
        modifier = Modifier,
        value = config.courseCardFontScale,
        valueRange = 0.80f..1.35f,
        backdrop = backdrop,
        label = { resources.getString(R.string.personalize_card_font, (it * 100).toInt()) },
        onCommit = {
            onUpdateConfig(
                PersonalizeCardFontSlider,
                config.copy(courseCardFontScale = it)
            )
        },
        onPreviewValueChange = {
            onPreviewConfig(
                PersonalizeCardFontSlider,
                config.copy(courseCardFontScale = it)
            )
        },
        previewSliderKey = preview.sliderKey,
        previewProgress = preview.progress,
        onSliderPreviewActiveChange = preview.onPreviewActiveChange,
        snapValue = 1f,
        onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeCardFontSlider, it) }
    )
}

@Composable
private fun PersonalizeContentGroup(
    mode: HomeMode,
    config: ScheduleConfigEntity,
    controlBackdrop: Backdrop?,
    popupBackdrop: Backdrop?,
    preview: PersonalizePreviewChannel,
    onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
) {
    val rowDensity = LocalDensity.current
    PersonalizeGroupTitle(stringResource(R.string.personalize_group_content), preview.sliderKey, preview.progress)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .personalizePreviewVisibility(preview.sliderKey, preview.progress),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.personalize_colored_text), style = MaterialTheme.typography.bodyMedium)
        LiquidControlToggle(
            checked = config.courseCardColoredTextEnabled,
            compact = true,
            onCheckedChange = {
                onUpdateConfig(
                    PersonalizeCardColoredTextChange,
                    config.copy(courseCardColoredTextEnabled = it)
                )
            },
            backdrop = controlBackdrop
        )
    }
    if (mode == HomeMode.Week) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .personalizePreviewVisibility(preview.sliderKey, preview.progress),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.personalize_show_location), style = MaterialTheme.typography.bodyMedium)
            LiquidControlToggle(
                checked = config.weekCardShowLocation,
                compact = true,
                onCheckedChange = {
                    onUpdateConfig(
                        PersonalizeWeekLocationChange,
                        config.copy(weekCardShowLocation = it)
                    )
                },
                backdrop = controlBackdrop
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .personalizePreviewVisibility(preview.sliderKey, preview.progress),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.personalize_show_teacher), style = MaterialTheme.typography.bodyMedium)
            LiquidControlToggle(
                checked = config.weekCardShowTeacher,
                compact = true,
                onCheckedChange = {
                    onUpdateConfig(
                        PersonalizeWeekTeacherChange,
                        config.copy(weekCardShowTeacher = it)
                    )
                },
                backdrop = controlBackdrop
            )
        }
        val textLayouts = listOf(
            WeekCardContentLayout.CURRENT to WeekCardTextAlignment.CENTER,
            WeekCardContentLayout.TOP to WeekCardTextAlignment.START,
            WeekCardContentLayout.TOP to WeekCardTextAlignment.CENTER,
            WeekCardContentLayout.MIDDLE to WeekCardTextAlignment.START,
            WeekCardContentLayout.MIDDLE to WeekCardTextAlignment.CENTER
        )
        val rowTextColor = LocalContentColor.current
        val rowTextStyle = MaterialTheme.typography.bodyMedium
        val rowMaxHeight = maxOf(48.dp, with(rowDensity) { rowTextStyle.lineHeight.toDp() } + 12.dp)
        MiuixTheme(
            colors = MiuixTheme.colorScheme.copy(
                onBackground = rowTextColor,
                onSurfaceVariantActions = rowTextColor.copy(alpha = 0.72f)
            )
        ) {
            SleepDownLiquidDropdownPreference(
                items = listOf(
                    stringResource(R.string.personalize_align_default),
                    stringResource(R.string.personalize_align_top_start),
                    stringResource(R.string.personalize_align_top_center),
                    stringResource(R.string.personalize_align_middle_start),
                    stringResource(R.string.personalize_align_middle_center)
                ),
                selectedIndex = if (config.weekCardContentLayout == WeekCardContentLayout.CURRENT) 0
                else 1 + (if (config.weekCardContentLayout in listOf(
                        WeekCardContentLayout.MIDDLE, WeekCardContentLayout.CENTERED
                    )
                ) 2 else 0) + (if (config.effectiveWeekCardTextAlignment() == WeekCardTextAlignment.CENTER) 1 else 0),
                title = stringResource(R.string.personalize_content_alignment),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = rowMaxHeight)
                    .personalizePreviewVisibility(preview.sliderKey, preview.progress),
                insideMargin = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                maxHeight = 260.dp,
                compactTextStyle = rowTextStyle,
                showAnchorPressFeedback = false,
                backdrop = popupBackdrop,
                config = config,
                onSelectedIndexChange = { index ->
                    textLayouts.getOrNull(index)?.let { (layout, alignment) ->
                        onUpdateConfig(
                            PersonalizeWeekLayoutChange,
                            config.copy(
                                weekCardContentLayout = layout,
                                weekCardTextAlignment = alignment
                            )
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun PersonalizeColorGroup(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    preview: PersonalizePreviewChannel,
    onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
    onOpenColorEditor: (CourseCardColorMode) -> Unit,
) {
    PersonalizeGroupTitle(stringResource(R.string.personalize_group_color), preview.sliderKey, preview.progress)
    val solidLabel = stringResource(R.string.personalize_color_solid)
    val gradientLabel = stringResource(R.string.personalize_color_gradient)
    val colorfulLabel = stringResource(R.string.personalize_color_colorful)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
    val labelWidth = remember(solidLabel, gradientLabel, colorfulLabel, labelStyle, density) {
        val maxTextPx = listOf(solidLabel, gradientLabel, colorfulLabel).maxOf {
            textMeasurer.measure(it, style = labelStyle, maxLines = 1, softWrap = false).size.width
        }
        val measuredDp = with(density) { maxTextPx.toDp() } + 14.dp + 3.dp + 4.dp
        measuredDp.coerceIn(64.dp, 112.dp)
    }
    CourseColorModeRow(
        title = solidLabel,
        iconRes = R.drawable.ic_color_solid,
        mode = CourseCardColorMode.SOLID,
        selectedMode = config.courseCardColorMode,
        presets = SolidCourseColorPresets.map { listOf(it) },
        selectedPreset = { it.firstOrNull() == config.cardColorArgb },
        customSelected = config.courseCardColorMode == CourseCardColorMode.SOLID &&
            SolidCourseColorPresets.none { it == config.cardColorArgb },
        backdrop = backdrop,
        labelWidth = labelWidth,
        modifier = Modifier.personalizePreviewVisibility(preview.sliderKey, preview.progress),
        onPresetSelected = { colors ->
            onUpdateConfig(
                PersonalizeCardColorChange,
                config.copy(
                    cardColorArgb = colors.first(),
                    courseCardColorMode = CourseCardColorMode.SOLID
                )
            )
        },
        onOpenPalette = { onOpenColorEditor(CourseCardColorMode.SOLID) }
    )
    CourseColorModeRow(
        title = gradientLabel,
        iconRes = R.drawable.ic_color_gradient,
        mode = CourseCardColorMode.GRADIENT,
        selectedMode = config.courseCardColorMode,
        presets = GradientCourseColorPresets.map { listOf(it) },
        selectedPreset = { it.firstOrNull() == config.cardColorArgb },
        customSelected = config.courseCardColorMode == CourseCardColorMode.GRADIENT &&
            GradientCourseColorPresets.none { it == config.cardColorArgb },
        backdrop = backdrop,
        labelWidth = labelWidth,
        modifier = Modifier.personalizePreviewVisibility(preview.sliderKey, preview.progress),
        onPresetSelected = { colors ->
            onUpdateConfig(
                PersonalizeCardColorChange,
                config.copy(
                    cardColorArgb = colors.first(),
                    courseCardColorMode = CourseCardColorMode.GRADIENT
                )
            )
        },
        onOpenPalette = { onOpenColorEditor(CourseCardColorMode.GRADIENT) }
    )
    CourseColorModeRow(
        title = colorfulLabel,
        iconRes = R.drawable.ic_color_colorful,
        mode = CourseCardColorMode.COLORFUL,
        selectedMode = config.courseCardColorMode,
        presets = listOf(AutomaticColorfulCoursePreview),
        selectedPreset = { config.courseCardPalette.isBlank() },
        customSelected = config.courseCardColorMode == CourseCardColorMode.COLORFUL &&
            config.courseCardPalette.isNotBlank(),
        backdrop = backdrop,
        labelWidth = labelWidth,
        modifier = Modifier.personalizePreviewVisibility(preview.sliderKey, preview.progress),
        onPresetSelected = {
            onUpdateConfig(
                PersonalizeCardColorChange,
                config.copy(
                    courseCardColorMode = CourseCardColorMode.COLORFUL,
                    courseCardPalette = ""
                )
            )
        },
        onOpenPalette = { onOpenColorEditor(CourseCardColorMode.COLORFUL) }
    )
}

@Composable
private fun PersonalizeMaterialGroup(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    preview: PersonalizePreviewChannel,
    nativeMaterialMode: NativeCourseCardMode?,
    nativeVisualMode: Boolean,
    onUpdateConfig: (String, ScheduleConfigEntity) -> Unit,
    onPreviewConfig: (String, ScheduleConfigEntity) -> Unit,
) {
    val resources = LocalContext.current.resources
    PersonalizeGroupTitle(stringResource(R.string.personalize_group_material), preview.sliderKey, preview.progress)
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val nativeMaterialActive = nativeMaterialMode?.enabled == true && !superPerformance
    val glassLocked = (!config.hasAnyWallpaper() && !nativeMaterialActive) || superPerformance
    nativeMaterialMode?.let { material ->
        if (nativeMaterialActive) {
            PersonalizeValueSlider(
                sliderKey = PersonalizeNativeCardTintSlider,
                modifier = Modifier,
                value = material.tintStrength,
                valueRange = 0f..1f,
                backdrop = backdrop,
                label = { resources.getString(R.string.personalize_card_tint_strength, (it * 100).toInt()) },
                onCommit = { material.onTintStrengthChange(it, true) },
                onPreviewValueChange = { material.onTintStrengthChange(it, false) },
                previewSliderKey = preview.sliderKey,
                previewProgress = preview.progress,
                onSliderPreviewActiveChange = { key, active ->
                    preview.onPreviewActiveChange(key, active)
                    if (!active) material.onPreviewFinished()
                },
                snapValue = 0.5f,
                onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeNativeCardTintSlider, it) }
            )
            PersonalizeValueSlider(
                sliderKey = PersonalizeNativeCardBlurSlider,
                modifier = Modifier,
                value = material.blurPercent,
                valueRange = 0f..100f,
                backdrop = backdrop,
                label = { resources.getString(R.string.personalize_glow_blur, it.toInt()) },
                onCommit = { material.onBlurPercentChange(it, true) },
                onPreviewValueChange = { material.onBlurPercentChange(it, false) },
                previewSliderKey = preview.sliderKey,
                previewProgress = preview.progress,
                onSliderPreviewActiveChange = { key, active ->
                    preview.onPreviewActiveChange(key, active)
                    if (!active) material.onPreviewFinished()
                },
                snapValue = 50f,
                onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeNativeCardBlurSlider, it) }
            )
        }
    }
    if (!nativeVisualMode) Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .personalizePreviewVisibility(preview.sliderKey, preview.progress),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.personalize_card_liquid_glass), style = MaterialTheme.typography.bodyMedium)
        LiquidControlToggle(
            checked = config.courseCardGlassEnabled && !glassLocked,
            compact = true,
            onCheckedChange = {
                onUpdateConfig(
                    PersonalizeCardGlassChange,
                    config.copy(courseCardGlassEnabled = it)
                )
            },
            enabled = !glassLocked,
            backdrop = backdrop
        )
    }
    if (glassLocked && !nativeVisualMode) {
        Text(
            stringResource(
                if (superPerformance) R.string.personalize_glass_locked_super_perf
                else R.string.personalize_glass_locked_no_wallpaper
            ),
            style = MaterialTheme.typography.bodySmall,
            color = personalizePanelForegroundColor(config).copy(alpha = 0.60f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 6.dp)
                .personalizePreviewVisibility(preview.sliderKey, preview.progress)
        )
    }
    if (!nativeVisualMode && config.courseCardGlassEnabled && !glassLocked) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .personalizePreviewVisibility(preview.sliderKey, preview.progress),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.personalize_outline_light), style = MaterialTheme.typography.bodyMedium)
            LiquidControlToggle(
                checked = config.courseCardOutlineLightEnabled,
                compact = true,
                onCheckedChange = {
                    onUpdateConfig(
                        PersonalizeCardOutlineLightChange,
                        config.copy(courseCardOutlineLightEnabled = it)
                    )
                },
                backdrop = backdrop
            )
        }
    } else if (!nativeVisualMode) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .personalizePreviewVisibility(preview.sliderKey, preview.progress),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.personalize_gaussian_blur), style = MaterialTheme.typography.bodyMedium)
            LiquidControlToggle(
                checked = config.courseCardGaussianBlurEnabled && !glassLocked,
                compact = true,
                onCheckedChange = {
                    onUpdateConfig(
                        PersonalizeCardGaussianBlurChange,
                        config.copy(courseCardGaussianBlurEnabled = it)
                    )
                },
                enabled = !glassLocked,
                backdrop = backdrop
            )
        }
    }
    val minimumCardAlpha = if (glassLocked) FlatCourseCardMinimumAlpha else 0f
    val alphaLabel = stringResource(
        when {
            !glassLocked &&
                config.courseCardGlassEnabled &&
                config.courseCardOutlineLightEnabled -> R.string.personalize_outline_light_strength
            !glassLocked && config.courseCardGlassEnabled -> R.string.personalize_card_tint_label
            else -> R.string.personalize_card_opacity_label
        }
    )
    if (!superPerformance && !nativeVisualMode) PersonalizeValueSlider(
        sliderKey = PersonalizeCardAlphaSlider,
        modifier = Modifier,
        value = config.cardAlpha.coerceIn(minimumCardAlpha, 1f),
        valueRange = minimumCardAlpha..1f,
        backdrop = backdrop,
        label = { "$alphaLabel ${(it * 100).toInt()}%" },
        onCommit = {
            onUpdateConfig(
                PersonalizeCardAlphaSlider,
                config.copy(cardAlpha = it)
            )
        },
        onPreviewValueChange = {
            onPreviewConfig(
                PersonalizeCardAlphaSlider,
                config.copy(cardAlpha = it)
            )
        },
        previewSliderKey = preview.sliderKey,
        previewProgress = preview.progress,
        onSliderPreviewActiveChange = preview.onPreviewActiveChange,
        snapValue = 0.5f,
        onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeCardAlphaSlider, it) }
    )
    if (
        !nativeVisualMode && (superPerformance || ((config.courseCardGlassEnabled || config.courseCardGaussianBlurEnabled) &&
            !glassLocked))
    ) {
        val maxCourseCardBlur = courseCardBlurMaximum(config.courseCardGlassEnabled)
        PersonalizeValueSlider(
            sliderKey = PersonalizeCardBlurSlider,
            modifier = Modifier,
            value = config.courseCardBlur.coerceIn(0f, maxCourseCardBlur) / maxCourseCardBlur * 100f,
            valueRange = 0f..100f,
            backdrop = backdrop,
            label = {
                if (superPerformance) resources.getString(
                    R.string.personalize_card_opacity_value,
                    (AppMaterialPreferences.effectivePolicy.opacity(it, 100f) * 100).toInt()
                ) else resources.getString(R.string.personalize_card_blur_value, it.toInt())
            },
            onCommit = {
                onUpdateConfig(
                    PersonalizeCardBlurSlider,
                    config.copy(courseCardBlur = it / 100f * maxCourseCardBlur)
                )
            },
            onPreviewValueChange = {
                onPreviewConfig(
                    PersonalizeCardBlurSlider,
                    config.copy(courseCardBlur = it / 100f * maxCourseCardBlur)
                )
            },
            previewSliderKey = preview.sliderKey,
            previewProgress = preview.progress,
            onSliderPreviewActiveChange = preview.onPreviewActiveChange,
            snapValue = 35f,
            onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeCardBlurSlider, it) }
        )
    }
    if (!nativeVisualMode && config.courseCardGlassEnabled && !glassLocked &&
        !AppMaterialPreferences.effectivePerformance
    ) {
        PersonalizeValueSlider(
            sliderKey = PersonalizeCardRefractionSlider,
            modifier = Modifier,
            value = config.courseCardRefractionStrength.coerceIn(0f, 1f),
            valueRange = 0f..1f,
            backdrop = backdrop,
            label = { resources.getString(R.string.personalize_refraction_strength, (it * 100f).toInt()) },
            onCommit = {
                onUpdateConfig(
                    PersonalizeCardRefractionSlider,
                    config.copy(courseCardRefractionStrength = it)
                )
            },
            onPreviewValueChange = {
                onPreviewConfig(
                    PersonalizeCardRefractionSlider,
                    config.copy(courseCardRefractionStrength = it)
                )
            },
            previewSliderKey = preview.sliderKey,
            previewProgress = preview.progress,
            onSliderPreviewActiveChange = preview.onPreviewActiveChange,
            snapValue = 0.5f,
            onTouchActiveChange = { preview.onTouchActiveChange(PersonalizeCardRefractionSlider, it) }
        )
    }
}

@Composable
private fun personalizePanelForegroundColor(config: ScheduleConfigEntity): ComposeColor =
    homeForegroundColor(config)
