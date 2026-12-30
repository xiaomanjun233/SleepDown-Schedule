package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.interaction.LauncherDragMotion
import kotlin.math.roundToInt

// ColorOS 17 `PressFeedbackHelper.java`: 1.0 -> 0.92 (200ms down, 340ms up).
private val TilePressDownEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
private val TilePressResumeEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

@Composable
internal fun CampusControlGridTile(
    backdrop: Backdrop?,
    card: CampusCardSnapshot,
    rowIndex: Int,
    pull: CampusPullState,
    grid: CampusGridMetrics,
    preblurred: Boolean,
    editing: Boolean,
    hidden: Boolean,
    foreground: Modifier,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !editing) 0.965f else 1f,
        animationSpec = if (editing) LauncherDragMotion.pickup else tween(
            durationMillis = if (pressed) 200 else 340,
            easing = if (pressed) TilePressDownEasing else TilePressResumeEasing,
        ),
        label = "campusTilePress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = if (hidden) 0f else pull.rowRevealProgress(rowIndex)
                scaleX = pull.rowScale(rowIndex) * pressScale
                scaleY = scaleX
                translationY = pull.rowOffsetPx(rowIndex)
            }
            .drawWithContent { if (!hidden && pull.rowRevealProgress(rowIndex) > 0.001f) drawContent() },
    ) {
        CampusControlCardSurface(
            backdrop = backdrop,
            highlighted = card.highlighted,
            preblurred = preblurred,
            interactiveSpotlight = !editing,
            observeSampleMotion = {
                pull.observeSampleMotion(rowIndex)
                pressScale
            },
            controlOutline = true,
            cornerRadius = if (card.size.tall) grid.tileRadius else grid.rowRadius,
            cornerWeight = card.size.cornerWeight,
            ambientGlowColor = card.ambientGlowColor,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !hidden && !editing,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            Box(Modifier.fillMaxSize().then(foreground)) { CampusCardContent(card, grid, editing) }
        }
    }
}

// Use the same content for the stationary card and the moving source of the detail transition.
@Composable
internal fun CampusCardContent(card: CampusCardSnapshot, grid: CampusGridMetrics, editing: Boolean = false) {
    if (!card.size.tall) {
        val compact = !card.size.wide
        val metric = listOfNotNull(card.heroValue, card.heroUnit).joinToString(" ")
        val detail = when {
            compact && card.compactSubtitle != null -> card.compactSubtitle
            card.examPreview != null -> if (compact) card.examPreview.countdown.ifBlank { card.examPreview.title }
            else listOf(card.examPreview.title, card.examPreview.timeLine).filter(String::isNotBlank).joinToString(" · ")
            metric.isNotBlank() -> if (compact || card.subtitle.isBlank()) metric else "$metric · ${card.subtitle}"
            else -> card.subtitle
        }
        CampusRowContent(
            grid.rowHeight, card.highlighted, card.title, detail, card.accent,
            card.icon, card.avatarBitmap, compact = compact, editing = editing,
        )
        return
    }
    if (card.centered) {
        val primary = if (card.highlighted) CampusControlTokens.HighlightTextPrimary else CampusControlTokens.TextPrimary
        val secondary = if (card.highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val iconSize = (grid.tileSide * 0.32f).coerceAtMost(56.dp)
            if (card.avatarBitmap != null) {
                Image(card.avatarBitmap.asImageBitmap(), null, Modifier.size(iconSize).clip(CircleShape), contentScale = ContentScale.Crop)
            } else {
                Icon(card.icon, null, tint = card.accent, modifier = Modifier.size(iconSize))
            }
            Text(
                card.title, color = primary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp,
                modifier = Modifier.padding(top = 7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.subtitle, color = secondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2,
                textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    CampusTileContent(card, grid.tileSide, editing)
}

@Composable
private fun CampusRowContent(
    rowHeight: Dp,
    highlighted: Boolean,
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    avatarBitmap: Bitmap?,
    compact: Boolean,
    editing: Boolean,
) {
    val titleColor = if (highlighted) CampusControlTokens.HighlightTextPrimary else CampusControlTokens.TextPrimary
    val subtitleColor = if (highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
    val arrowTint = if (highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
    val horizontalPad = if (compact) (rowHeight * 0.16f).coerceIn(9.dp, 13.dp) else (rowHeight * 0.19f).coerceIn(12.dp, 18.dp)
    val avatarSize = (rowHeight * (if (compact) 0.60f else 0.70f)).coerceIn(31.dp, 48.dp)
    val iconSize = (avatarSize * 0.58f).coerceIn(19.dp, 28.dp)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 12.dp),
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.campus_profile_avatar_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .border(
                        width = 1.dp,
                        color = if (highlighted) Color(0x26000000) else Color(0x38FFFFFF),
                        shape = CircleShape,
                    ),
            )
        } else {
            Box(
                Modifier.size(avatarSize).background(titleColor.copy(alpha = 0.105f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(iconSize))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = if (compact) 14.sp else 17.sp,
                lineHeight = if (compact) 18.sp else 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = if (compact) 11.sp else 13.sp,
                lineHeight = if (compact) 14.sp else 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!compact && !editing) Icon(
            imageVector = CouiIcons.Next,
            contentDescription = null,
            tint = arrowTint,
            modifier = Modifier.size(width = 12.dp, height = 24.dp),
        )
    }
}

@Composable
private fun CampusTileContent(card: CampusCardSnapshot, side: Dp, editing: Boolean) {
    val compact = side < 148.dp || LocalDensity.current.fontScale > 1.15f
    val inset = minOf(21.dp, side * 0.10f)
    val primary = CampusControlTokens.TextPrimary
    val secondary = CampusControlTokens.TextSecondary
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = inset, end = inset, top = inset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        ) {
            Icon(card.icon, null, tint = card.accent, modifier = Modifier.size(if (compact) 19.dp else 21.dp))
            Text(
                card.title, modifier = Modifier.weight(1f), color = primary,
                fontSize = if (compact) 13.sp else 14.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!editing) Icon(CouiIcons.Next, null, tint = secondary, modifier = Modifier.size(10.dp, 20.dp))
        }
        val exam = card.examPreview
        if (exam != null) {
            // Simplified todo-style mini card showing only this exam's relevant info.
            val miniInset = (inset * 0.85f).coerceAtLeast(10.dp)
            val cardShape = CouiShape(14.dp, 2.5f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = miniInset, end = miniInset, top = if (compact) 8.dp else 10.dp, bottom = miniInset),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithCache {
                            val clipOutline = Path().apply {
                                addOutline(cardShape.createOutline(size, layoutDirection, this@drawWithCache))
                            }
                            onDrawWithContent {
                                clipPath(clipOutline) { this@onDrawWithContent.drawContent() }
                            }
                        }
                        .background(Color(0x1EFFFFFF))
                        .border(0.75.dp, Color(0x24FFFFFF), cardShape)
                        .padding(horizontal = 9.dp, vertical = if (compact) 7.dp else 9.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(if (exam.locationLine.isNotBlank()) 40.dp else 28.dp)
                                .clip(CouiCapsuleShape)
                                .background(CampusControlTokens.AccentExams),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = exam.title,
                                color = primary,
                                fontSize = if (compact) 12.sp else 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (exam.timeLine.isNotBlank()) {
                                Text(
                                    text = exam.timeLine,
                                    color = secondary,
                                    fontSize = if (compact) 10.5.sp else 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (exam.locationLine.isNotBlank()) {
                                Text(
                                    text = exam.locationLine,
                                    color = secondary,
                                    fontSize = if (compact) 10.5.sp else 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (exam.countdown.isNotBlank() || exam.moreCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (exam.countdown.isNotBlank()) {
                            Text(
                                text = exam.countdown,
                                color = if (exam.urgent) CampusControlTokens.AccentExams else secondary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(CouiCapsuleShape)
                                    .background(
                                        if (exam.urgent) CampusControlTokens.AccentExams.copy(alpha = 0.20f)
                                        else Color(0x1EFFFFFF),
                                    )
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
                            )
                        }
                        if (exam.moreCount > 1) {
                            Text(
                                text = stringResource(R.string.campus_home_exam_more, exam.moreCount),
                                color = secondary,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else if (card.heroValue == null) {
            // Center strictly within the remaining area below the title header.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = inset),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    card.subtitle,
                    color = secondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            // A shared middle band keeps adjacent metrics aligned even when only one has a unit.
            val showHeroAction = !editing && card.onHeroActionClick != null && card.heroActionIcon != null
            val eyeBaselinePx = with(LocalDensity.current) { 18.dp.roundToPx() }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = inset,
                        end = if (showHeroAction) (inset - 7.dp).coerceAtLeast(0.dp) else inset,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val shortValue = card.heroValue.length <= 5
                    val metricSize = when {
                        !shortValue -> if (compact) 16.sp else 18.sp
                        compact -> 22.sp
                        else -> 26.sp
                    }
                    Text(
                        card.heroValue, modifier = Modifier.alignByBaseline(),
                        color = card.heroAccent, fontSize = metricSize, lineHeight = metricSize * 1.16f,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!card.heroUnit.isNullOrBlank()) {
                        Text(
                            card.heroUnit, modifier = Modifier.alignByBaseline(), color = secondary,
                            fontSize = if (compact) 11.sp else 12.sp, lineHeight = 15.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (showHeroAction) {
                        Spacer(Modifier.weight(1f))
                        val eyeInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(width = 30.dp, height = 26.dp)
                                .alignBy { eyeBaselinePx }
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = eyeInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = card.onHeroActionClick!!,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = card.heroActionIcon!!,
                                contentDescription = card.heroActionContentDescription,
                                tint = secondary.copy(alpha = 0.78f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = inset, end = inset, bottom = inset)
                    .height(
                        if (card.progressFraction != null && !card.headline.isNullOrBlank()) {
                            if (compact) 40.dp else 44.dp
                        } else if (compact) 33.dp else 39.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
            ) {
                if (card.progressFraction != null) {
                    if (!card.headline.isNullOrBlank()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                card.headline, modifier = Modifier.weight(1f), color = primary,
                                fontSize = if (compact) 11.sp else 12.sp, lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${(card.progressFraction * 100f).roundToInt()}%", color = card.accent,
                                fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).height(5.dp)
                            .clip(CouiCapsuleShape).background(Color(0x2EFFFFFF)),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(card.progressFraction).fillMaxHeight()
                                .clip(CouiCapsuleShape).background(card.accent),
                        )
                    }
                } else if (!card.headline.isNullOrBlank()) {
                    Text(
                        card.headline, color = primary, fontSize = 13.sp, lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.subtitle, modifier = Modifier.weight(1f), color = secondary,
                        fontSize = if (compact) 11.sp else 12.sp, lineHeight = 15.sp,
                        maxLines = if (card.headline == null && card.progressFraction == null) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.progressFraction != null && card.headline.isNullOrBlank()) {
                        Text(
                            "${(card.progressFraction * 100f).roundToInt()}%", color = card.accent,
                            fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
