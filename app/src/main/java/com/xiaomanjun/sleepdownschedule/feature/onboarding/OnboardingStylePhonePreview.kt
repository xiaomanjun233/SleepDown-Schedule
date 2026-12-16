package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flat schematic phone preview aligned with `theme_preview_day_light.xml` (180x392 coordinate space)
 * used in `SettingsThemeModeUi`:
 * - `凝光视效` (isGlow = true): clean `#F0F2F6` canvas, satin white cards/dock, pastel `#A5CDFA`/`#A4DCCB`
 *   course blocks, and an animated directional luminous contour stroke (`流光轮廓`) responding live to `contourAlpha`.
 * - `液态玻璃` (isGlow = false): clean flat geometric pastel wallpaper waves visibly refracting through
 *   translucent crystal cards & 3+1 Dock with white specular highlights and subtle cyan/pink glass rim edges.
 */
@Composable
internal fun SchematicVisualModePhonePreview(
    isGlow: Boolean,
    contourAlphaProvider: () -> Float,
    shimmerProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        // Only the drawing changes on an animation frame. Keep the selectable row stable.
        val contourAlpha = contourAlphaProvider()
        val shimmer = shimmerProvider()
        val sx = size.width / 180f
        val sy = size.height / 392f
        val u = (sx + sy) * 0.5f

        fun rRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Color) {
            drawRoundRect(
                color = color,
                topLeft = Offset(left * sx, top * sy),
                size = Size((right - left) * sx, (bottom - top) * sy),
                cornerRadius = CornerRadius(radius * sx, radius * sy),
            )
        }

        fun rRectStroke(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            radius: Float,
            brush: Brush,
            strokeWidth: Float,
            alpha: Float = 1f,
        ) {
            drawRoundRect(
                brush = brush,
                topLeft = Offset(left * sx, top * sy),
                size = Size((right - left) * sx, (bottom - top) * sy),
                cornerRadius = CornerRadius(radius * sx, radius * sy),
                alpha = alpha,
                style = Stroke(width = strokeWidth * u),
            )
        }

        fun drawGlowContour(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            radius: Float,
            phaseOffset: Float = 0f,
            darkSurface: Boolean = false,
        ) {
            // Real ColorOS 凝光 uses crisp white/tinted hairline rims with gentle specular sweep when contour is active
            val w = (right - left) * sx
            val h = (bottom - top) * sy
            val baseRim = if (darkSurface) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f)
            rRectStroke(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                brush = Brush.verticalGradient(listOf(baseRim, baseRim.copy(alpha = baseRim.alpha * 0.35f))),
                strokeWidth = 1.0f,
            )
            if (contourAlpha <= 0.01f) return
            val cx = left * sx + w * (0.5f + 0.42f * cos(shimmer + phaseOffset))
            val cy = top * sy + h * (0.5f + 0.42f * sin(shimmer + phaseOffset))
            rRectStroke(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = if (darkSurface) 0.72f else 0.96f),
                    0.50f to Color(if (darkSurface) 0xFF7CB7FF else 0xFF8CC5FF).copy(alpha = 0.65f),
                    1f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = maxOf(w, h) * 0.68f,
                ),
                strokeWidth = 1.55f,
                alpha = contourAlpha,
            )
        }

        fun drawGlassCardDecor(left: Float, top: Float, right: Float, bottom: Float, radius: Float, phaseOffset: Float = 0f) {
            val l = left * sx
            val t = top * sy
            val r = right * sx
            val b = bottom * sy
            val cardClip = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(l, t, r, b),
                        cornerRadius = CornerRadius(radius * sx, radius * sy),
                    ),
                )
            }
            // Subtle gliding specular glass sheen inside the card
            clipPath(cardClip) {
                val glintX = l + (r - l) * (0.5f + 0.42f * sin(shimmer + phaseOffset))
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.34f), Color.Transparent),
                        start = Offset(glintX - 24f * sx, t),
                        end = Offset(glintX + 24f * sx, b),
                    ),
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                )
            }
            // Crisp chromatic specular glass bevel rim
            rRectStroke(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f),
                        Color(0xBB67E8F9),
                        Color(0xAAF472B6),
                        Color.White.copy(alpha = 0.85f),
                    ),
                    start = Offset(l, t),
                    end = Offset(r, b),
                ),
                strokeWidth = 2.0f,
            )
            // Top curved glass highlight glint
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.88f), Color.Transparent),
                    startX = l + (r - l) * 0.14f,
                    endX = l + (r - l) * 0.86f,
                ),
                start = Offset(l + (r - l) * 0.14f, t + 2.2f * sy),
                end = Offset(l + (r - l) * 0.86f, t + 2.2f * sy),
                strokeWidth = 1.6f * u,
                cap = StrokeCap.Round,
            )
        }

        // 1. Outer flat bezel matching theme_preview_day_light.xml (#707B8B, r=25)
        rRect(0f, 0f, 180f, 392f, 25f, Color(0xFF707B8B))

        // 2. Inner screen clipped to (2..178, 2..390, r=23)
        val innerScreenPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(2f * sx, 2f * sy, 178f * sx, 390f * sy),
                    cornerRadius = CornerRadius(23f * sx, 23f * sy),
                ),
            )
        }
        clipPath(innerScreenPath) {
            if (isGlow) {
                // Authentic ColorOS Light + Dark 凝光 split preview matching real Today View screenshots
                fun drawGlowScene(darkSurface: Boolean) {
                    val canvasBg = if (darkSurface) Color(0xFF15171D) else Color(0xFFF0F2F7)
                    val cardBg = if (darkSurface) Color(0xFF20222A) else Color(0xFFFFFFFF)
                    val primaryInk = if (darkSurface) Color(0xFFE7EAF0) else Color(0xFF1C2029)
                    val mutedInk = if (darkSurface) Color(0xFF8E95A4) else Color(0xFF98A2B3)
                    val pillBg = if (darkSurface) Color(0xFF37547C) else Color(0xFFA2C8FB)
                    val redAccent = if (darkSurface) Color(0xFFEF5350) else Color(0xFFD93832)

                    drawRect(color = canvasBg)

                    // 1) Status bar & Header (`第14周 / 12月3日 周四` + 2 circular edit/more buttons)
                    rRect(16f, 17f, 36f, 20f, 1.5f, primaryInk)
                    rRect(129f, 16f, 132f, 20f, 1f, mutedInk)
                    rRect(135f, 14f, 138f, 20f, 1f, mutedInk)
                    rRect(141f, 12f, 144f, 20f, 1f, mutedInk)
                    rRect(151f, 14f, 163f, 20f, 2f, primaryInk)

                    rRect(16f, 40f, 51f, 43.5f, 1.5f, mutedInk)
                    rRect(16f, 50f, 90f, 57.5f, 2.5f, primaryInk)

                    listOf(128f, 155f).forEachIndexed { idx, cx ->
                        drawCircle(color = cardBg, radius = 11f * u, center = Offset(cx * sx, 49f * sy))
                        drawCircle(
                            color = Color.White.copy(alpha = if (darkSurface) 0.14f else 0.90f),
                            radius = 11f * u,
                            center = Offset(cx * sx, 49f * sy),
                            style = Stroke(width = (1.1f + 0.5f * contourAlpha) * u),
                        )
                        if (idx == 0) {
                            val editPath = Path().apply {
                                moveTo(131.5f * sx, 46.5f * sy)
                                lineTo(131.5f * sx, 53f * sy)
                                lineTo(124.5f * sx, 53f * sy)
                                lineTo(124.5f * sx, 46.5f * sy)
                                lineTo(128f * sx, 46.5f * sy)
                                moveTo(127.5f * sx, 50.5f * sy)
                                lineTo(132.5f * sx, 45f * sy)
                            }
                            drawPath(
                                path = editPath,
                                color = primaryInk,
                                style = Stroke(width = 1.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        } else {
                            listOf(45f, 49f, 53f).forEach { dy ->
                                drawCircle(color = primaryInk, radius = 1.15f * u, center = Offset(155f * sx, dy * sy))
                            }
                        }
                    }

                    // 2) Centered `第8节` sky-blue pill
                    rRect(69f, 70f, 111f, 83f, 6.5f, pillBg)
                    rRect(81f, 75f, 99f, 78f, 1.5f, Color.White.copy(alpha = 0.92f))

                    // 3) Real TodayAgentCard (countdown header + glowing red progress bar + soft bottom ember + AI line)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to cardBg,
                            0.62f to cardBg,
                            1f to if (darkSurface) Color(0xFF332125) else Color(0xFFFAEDEF),
                        ),
                        topLeft = Offset(14f * sx, 92f * sy),
                        size = Size(152f * sx, 68f * sy),
                        cornerRadius = CornerRadius(14f * sx, 14f * sy),
                    )
                    drawGlowContour(14f, 92f, 166f, 160f, 14f, phaseOffset = 0f, darkSurface = darkSurface)
                    rRect(24f, 102f, 50f, 106.5f, 2f, redAccent)
                    rRect(55f, 102f, 126f, 106.5f, 2f, primaryInk)
                    rRect(138f, 102f, 156f, 106.5f, 2f, redAccent)
                    rRect(24f, 114f, 94f, 117.5f, 1.5f, mutedInk)
                    rRect(116f, 114f, 156f, 117.5f, 1.5f, mutedInk)
                    // Progress bar track + glowing red fill
                    rRect(24f, 126f, 156f, 130f, 2f, if (darkSurface) Color(0x28FFFFFF) else Color(0x16000000))
                    rRect(24f, 126f, 92f, 130f, 2f, redAccent)
                    drawCircle(color = Color.White, radius = 2.6f * u, center = Offset(92f * sx, 128f * sy))
                    // AI assistant footer line
                    rRect(24f, 138f, 64f, 141.5f, 1.5f, primaryInk)
                    rRect(24f, 148f, 58f, 151f, 1.2f, mutedInk)
                    rRect(102f, 148f, 156f, 151f, 1.2f, mutedInk)

                    // 4) Timeline `下午 ——` + `16:45 - 18:25` capsule pill
                    rRect(16f, 174f, 34f, 177.5f, 1.5f, primaryInk)
                    rRect(42f, 175.5f, 122f, 176.5f, 0.5f, mutedInk.copy(alpha = 0.45f))
                    rRect(130f, 174f, 164f, 177.5f, 1.5f, mutedInk)

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (darkSurface) listOf(Color(0xFF565268), Color(0xFF676178))
                            else listOf(Color(0xFFEEEAFC), Color(0xFFD0BEF7)),
                        ),
                        topLeft = Offset(14f * sx, 187f * sy),
                        size = Size(68f * sx, 16f * sy),
                        cornerRadius = CornerRadius(8f * sx, 8f * sy),
                    )
                    drawGlowContour(14f, 187f, 82f, 203f, 8f, phaseOffset = 0.8f, darkSurface = darkSurface)
                    rRect(25f, 193.5f, 71f, 196.5f, 1.5f, if (darkSurface) primaryInk else Color(0xFF282040))

                    // 5) Real lavender Course Card with top-to-bottom sheen
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (darkSurface) listOf(Color(0xFF474957), Color(0xFF69637A))
                            else listOf(Color(0xFFF3F0FC), Color(0xFFD3C5FA)),
                        ),
                        topLeft = Offset(14f * sx, 211f * sy),
                        size = Size(152f * sx, 58f * sy),
                        cornerRadius = CornerRadius(14f * sx, 14f * sy),
                    )
                    drawGlowContour(14f, 211f, 166f, 269f, 14f, phaseOffset = 1.6f, darkSurface = darkSurface)
                    rRect(24f, 223f, 124f, 228f, 2f, if (darkSurface) Color(0xFFE7EAF0) else Color(0xFF1F1A38))
                    rRect(24f, 237f, 92f, 240.5f, 1.5f, if (darkSurface) Color(0xFFB8BDCB) else Color(0xFF3E3859))
                    rRect(24f, 247f, 66f, 250.5f, 1.5f, if (darkSurface) Color(0xFFB8BDCB) else Color(0xFF3E3859))

                    // 6) Real 3+1 COUI Bottom Dock (`今日 / 课程表 / 设置` + circular sky-blue `+`)
                    rRect(14f, 340f, 128f, 372f, 16f, cardBg)
                    drawGlowContour(14f, 340f, 128f, 372f, 16f, phaseOffset = 2.6f, darkSurface = darkSurface)
                    rRect(18f, 343f, 50f, 369f, 13f, if (darkSurface) Color(0xFF2D3340) else Color(0xFFEAF2FF))

                    drawRoundRect(
                        color = Color(0xFF4B9EFF),
                        topLeft = Offset(29f * sx, 347f * sy),
                        size = Size(10f * sx, 9f * sy),
                        cornerRadius = CornerRadius(2f * sx, 2f * sy),
                        style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    rRect(29f, 361f, 39f, 363f, 1f, Color(0xFF4B9EFF))

                    drawRoundRect(
                        color = mutedInk,
                        topLeft = Offset(67f * sx, 347f * sy),
                        size = Size(10f * sx, 9f * sy),
                        cornerRadius = CornerRadius(2f * sx, 2f * sy),
                        style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    rRect(67f, 361f, 77f, 363f, 1f, mutedInk)

                    drawCircle(color = mutedInk, radius = 4.6f * u, center = Offset(110f * sx, 351.5f * sy))
                    drawCircle(color = cardBg, radius = 1.8f * u, center = Offset(110f * sx, 351.5f * sy))
                    rRect(105f, 361f, 115f, 363f, 1f, mutedInk)

                    drawCircle(
                        color = Color(if (darkSurface) 0xFF5694DF else 0xFF69AEFA),
                        radius = 16f * u,
                        center = Offset(149f * sx, 356f * sy),
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(149f * sx, 349f * sy),
                        end = Offset(149f * sx, 363f * sy),
                        strokeWidth = 2.4f * u,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(142f * sx, 356f * sy),
                        end = Offset(156f * sx, 356f * sy),
                        strokeWidth = 2.4f * u,
                        cap = StrokeCap.Round,
                    )
                    rRect(65f, 381f, 115f, 383.5f, 1.25f, mutedInk)
                }

                // Draw Light 凝光 base, then diagonally clip Dark 凝光 across lower-right half ("结合真正的深浅色凝光画")
                drawGlowScene(darkSurface = false)
                val darkSplit = Path().apply {
                    moveTo(size.width * 1.05f, size.height * 0.28f)
                    lineTo(size.width * 1.05f, size.height * 1.02f)
                    lineTo(-size.width * 0.05f, size.height * 1.02f)
                    lineTo(-size.width * 0.05f, size.height * 0.64f)
                    close()
                }
                clipPath(darkSplit) {
                    drawGlowScene(darkSurface = true)
                }
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.72f), Color(0xFF93C5FD).copy(alpha = 0.52f)),
                        start = Offset(0f, size.height * 0.64f),
                        end = Offset(size.width, size.height * 0.28f),
                    ),
                    start = Offset(-size.width * 0.02f, size.height * 0.635f),
                    end = Offset(size.width * 1.02f, size.height * 0.285f),
                    strokeWidth = 1.4f * u,
                )
            } else {
                // Liquid Glass preview below
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFDFEEFF), Color(0xFFEDE8FF), Color(0xFFFFE8F3)),
                ),
            )
            drawCircle(
                color = Color(0xFF60B5FF).copy(alpha = 0.56f),
                radius = 74f * u,
                center = Offset(34f * sx, 98f * sy),
            )
            drawCircle(
                color = Color(0xFFF472B6).copy(alpha = 0.44f),
                radius = 78f * u,
                center = Offset(152f * sx, 204f * sy),
            )
            drawCircle(
                color = Color(0xFF818CF8).copy(alpha = 0.46f),
                radius = 76f * u,
                center = Offset(42f * sx, 336f * sy),
            )
            val wavePath = Path().apply {
                moveTo(-12f * sx, 162f * sy)
                cubicTo(
                    52f * sx, 124f * sy,
                    126f * sx, 256f * sy,
                    192f * sx, 214f * sy,
                )
            }
            drawPath(
                path = wavePath,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xAA38BDF8), Color(0xCCFFFFFF), Color(0xAAF472B6)),
                ),
                style = Stroke(width = 24f * u, cap = StrokeCap.Round),
            )

            val darkInk = Color(0xFF2B3442)
            val mutedInk = Color(0xFF64748B)
            val cardInk = Color(0xFF234264)
            val surfaceFill = Color.White.copy(alpha = 0.48f)

            // 3. Status bar
            rRect(16f, 17f, 36f, 20f, 1.5f, darkInk)
            rRect(129f, 16f, 132f, 20f, 1f, mutedInk)
            rRect(135f, 14f, 138f, 20f, 1f, mutedInk)
            rRect(141f, 12f, 144f, 20f, 1f, mutedInk)
            rRect(151f, 14f, 163f, 20f, 2f, darkInk)

            // 4. Header skeleton + 2 circular action buttons
            rRect(16f, 40f, 51f, 43f, 1.5f, mutedInk)
            rRect(57f, 40f, 73f, 43f, 1.5f, mutedInk)
            rRect(16f, 50f, 77f, 57f, 2.5f, darkInk)
            rRect(82f, 50f, 102f, 57f, 2.5f, darkInk)

            // Action button 1 (edit) & 2 (more)
            listOf(126f, 155f).forEachIndexed { idx, cx ->
                drawCircle(color = surfaceFill, radius = 12f * u, center = Offset(cx * sx, 49f * sy))
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White, Color(0xAA67E8F9), Color(0x99F472B6)),
                        start = Offset((cx - 12f) * sx, 37f * sy),
                        end = Offset((cx + 12f) * sx, 61f * sy),
                    ),
                    radius = 12f * u,
                    center = Offset(cx * sx, 49f * sy),
                    style = Stroke(width = 1.8f * u),
                )
                if (idx == 0) {
                    val editPath = Path().apply {
                        moveTo(130f * sx, 46f * sy)
                        lineTo(130f * sx, 54f * sy)
                        lineTo(122f * sx, 54f * sy)
                        lineTo(122f * sx, 46f * sy)
                        lineTo(126f * sx, 46f * sy)
                        moveTo(125f * sx, 51f * sy)
                        lineTo(131f * sx, 44f * sy)
                    }
                    drawPath(
                        path = editPath,
                        color = darkInk,
                        style = Stroke(width = 1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else {
                    listOf(44.5f, 49f, 53.5f).forEach { dy ->
                        drawCircle(color = darkInk, radius = 1.2f * u, center = Offset(155f * sx, dy * sy))
                    }
                }
            }

            // 5. Today AI Card (14..166, 78..114, r=12)
            rRect(14f, 78f, 166f, 114f, 12f, surfaceFill)
            drawGlassCardDecor(14f, 78f, 166f, 114f, 12f, phaseOffset = 0f)
            val starPath = Path().apply {
                moveTo(28f * sx, 86f * sy)
                lineTo(30.5f * sx, 92.5f * sy)
                lineTo(37f * sx, 95f * sy)
                lineTo(30.5f * sx, 97.5f * sy)
                lineTo(28f * sx, 104f * sy)
                lineTo(25.5f * sx, 97.5f * sy)
                lineTo(19f * sx, 95f * sy)
                lineTo(25.5f * sx, 92.5f * sy)
                close()
            }
            drawPath(starPath, color = Color(0xFF2787F5))
            rRect(44f, 88f, 117f, 91.5f, 1.75f, darkInk)
            rRect(44f, 98f, 146f, 100.5f, 1.25f, mutedInk)

            // 6. Section label
            rRect(16f, 130f, 36f, 133f, 1.5f, mutedInk)

            // 7. Course 1 time pill & card
            rRect(14f, 142f, 73f, 154f, 6f, Color.White.copy(alpha = 0.56f))
            rRectStroke(
                14f, 142f, 73f, 154f, 6f,
                Brush.linearGradient(listOf(Color.White, Color(0xAA67E8F9))),
                strokeWidth = 1.4f,
            )
            rRect(22f, 147f, 35f, 149f, 1f, mutedInk)
            rRect(40f, 147f, 63f, 149f, 1f, mutedInk)

            rRect(14f, 159f, 166f, 212f, 12f, Color(0xFF7CC0FF).copy(alpha = 0.44f))
            drawGlassCardDecor(14f, 159f, 166f, 212f, 12f, phaseOffset = 1.1f)
            rRect(26f, 171f, 103f, 176f, 2f, cardInk)
            rRect(26f, 183f, 79f, 185.5f, 1.25f, cardInk)
            rRect(26f, 191f, 64f, 193.5f, 1.25f, cardInk)

            // 8. Course 2 time pill & card
            rRect(14f, 220f, 73f, 232f, 6f, Color.White.copy(alpha = 0.56f))
            rRectStroke(
                14f, 220f, 73f, 232f, 6f,
                Brush.linearGradient(listOf(Color.White, Color(0xAAF472B6))),
                strokeWidth = 1.4f,
            )
            rRect(22f, 225f, 35f, 227f, 1f, mutedInk)
            rRect(40f, 225f, 63f, 227f, 1f, mutedInk)

            rRect(14f, 237f, 166f, 290f, 12f, Color(0xFF76D9BE).copy(alpha = 0.44f))
            drawGlassCardDecor(14f, 237f, 166f, 290f, 12f, phaseOffset = 2.2f)
            rRect(26f, 249f, 86f, 254f, 2f, cardInk)
            rRect(26f, 261f, 79f, 263.5f, 1.25f, cardInk)
            rRect(26f, 269f, 64f, 271.5f, 1.25f, cardInk)

            // 9. Bottom 3+1 Dock — Liquid Glass features a convex refractive glass LENS active pill (vs solid COUI fill)
            rRect(14f, 340f, 128f, 372f, 16f, Color.White.copy(alpha = 0.42f))
            drawGlassCardDecor(14f, 340f, 128f, 372f, 16f, phaseOffset = 2.8f)

            // Magnifying convex droplet lens pill (`透镜`) on Tab 1
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FFFFFF), Color(0x3838BDF8), Color.Transparent),
                    center = Offset(34f * sx, 357f * sy),
                    radius = 22f * u,
                ),
                topLeft = Offset(16f * sx, 341f * sy),
                size = Size(36f * sx, 30f * sy),
                cornerRadius = CornerRadius(15f * sx, 15f * sy),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.94f),
                    0.46f to Color.White.copy(alpha = 0.44f),
                    0.82f to Color(0xFFBAE6FD).copy(alpha = 0.36f),
                    1f to Color.White.copy(alpha = 0.78f),
                ),
                topLeft = Offset(18f * sx, 343f * sy),
                size = Size(32f * sx, 26f * sy),
                cornerRadius = CornerRadius(13f * sx, 13f * sy),
            )
            // Specular curved dome highlight inside the top of the glass lens
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Transparent)),
                topLeft = Offset(22f * sx, 344.2f * sy),
                size = Size(24f * sx, 7.5f * sy),
                cornerRadius = CornerRadius(4f * sx, 4f * sy),
            )
            rRectStroke(
                18f, 343f, 50f, 369f, 13f,
                Brush.linearGradient(
                    colors = listOf(Color.White, Color(0xCC67E8F9), Color(0xCCF472B6), Color.White),
                    start = Offset(18f * sx, 343f * sy),
                    end = Offset(50f * sx, 369f * sy),
                ),
                strokeWidth = 1.6f,
            )

            // Tab 1 (Day)
            drawRoundRect(
                color = Color(0xFF2787F5),
                topLeft = Offset(29f * sx, 347f * sy),
                size = Size(10f * sx, 9f * sy),
                cornerRadius = CornerRadius(2f * sx, 2f * sy),
                style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val clockHand = Path().apply {
                moveTo(34f * sx, 349f * sy)
                lineTo(34f * sx, 352f * sy)
                lineTo(37f * sx, 352f * sy)
            }
            drawPath(
                clockHand,
                color = Color(0xFF2787F5),
                style = Stroke(width = 1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            rRect(29f, 361f, 39f, 363f, 1f, Color(0xFF2787F5))

            // Tab 2 (Week)
            drawRoundRect(
                color = mutedInk,
                topLeft = Offset(67f * sx, 347f * sy),
                size = Size(10f * sx, 9f * sy),
                cornerRadius = CornerRadius(2f * sx, 2f * sy),
                style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawLine(
                color = mutedInk,
                start = Offset(70f * sx, 350f * sy),
                end = Offset(74f * sx, 350f * sy),
                strokeWidth = 1.5f * u,
                cap = StrokeCap.Round,
            )
            rRect(67f, 361f, 77f, 363f, 1f, mutedInk)

            // Tab 3 (Settings)
            drawCircle(color = mutedInk, radius = 5f * u, center = Offset(110f * sx, 351.5f * sy))
            drawCircle(color = Color.White, radius = 2f * u, center = Offset(110f * sx, 351.5f * sy))
            rRect(105f, 361f, 115f, 363f, 1f, mutedInk)

            // Right circular `+` button
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xDD38BDF8), Color(0xCC2563EB)),
                    center = Offset(145f * sx, 350f * sy),
                    radius = 20f * u,
                ),
                radius = 16f * u,
                center = Offset(149f * sx, 356f * sy),
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, Color(0xAA67E8F9), Color(0x99F472B6)),
                    start = Offset(133f * sx, 340f * sy),
                    end = Offset(165f * sx, 372f * sy),
                ),
                radius = 16f * u,
                center = Offset(149f * sx, 356f * sy),
                style = Stroke(width = 2.0f * u),
            )
            drawLine(
                color = Color.White,
                start = Offset(149f * sx, 349f * sy),
                end = Offset(149f * sx, 363f * sy),
                strokeWidth = 2.4f * u,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = Offset(142f * sx, 356f * sy),
                end = Offset(156f * sx, 356f * sy),
                strokeWidth = 2.4f * u,
                cap = StrokeCap.Round,
            )

                // 10. Home indicator pill
                rRect(65f, 381f, 115f, 383.5f, 1.25f, mutedInk)
            }
        }
    }
}
