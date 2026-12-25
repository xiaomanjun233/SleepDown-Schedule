package com.xiaomanjun.sleepdownschedule.backdrop

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.BackdropRenderOptions
import com.sleepdown.backdrop.BackdropViewport
import com.sleepdown.backdrop.backdrops.MaterialBackdrop
import com.sleepdown.backdrop.drawBackdrop
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperCropState
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperPixels
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperTexturePyramid
import com.xiaomanjun.sleepdownschedule.core.wallpaper.calculateFocusCropRect
import kotlin.math.roundToInt

internal data class CourseWallpaperFrame(
    val bitmap: Bitmap, val coordinates: LayoutCoordinates, val crop: Rect, val dim: Float,
)

internal val LocalCourseBackdropViewport = compositionLocalOf<BackdropViewport?> { null }

/** One wallpaper source for both course materials, with a shared filtered surface for the bodies. */
internal class CourseMaterialSampling(
    val filtered: MaterialBackdrop,
    private val pixels: State<WallpaperPixels?>,
    val texturePyramid: State<WallpaperTexturePyramid?> = mutableStateOf(null),
    val textureRadiusPx: State<Float> = mutableStateOf(filtered.filter?.radiusPx ?: 0f),
    private val samplingDim: () -> Float,
) : Backdrop by filtered {
    val textureRenderer by lazy {
        if (Build.VERSION.SDK_INT >= 33) CourseTextureRenderer() else null
    }
    val contourPrograms by lazy {
        if (Build.VERSION.SDK_INT >= 33)
            com.itos.coui.effect.CouiContourPrograms(com.itos.coui.effect.CouiContourStyle.LauncherFolder)
        else null
    }
    val causticPrograms by lazy {
        if (Build.VERSION.SDK_INT >= 34) com.itos.coui.effect.CouiCausticPrograms() else null
    }
    val supportsTexture: Boolean get() = Build.VERSION.SDK_INT >= 33 && hasStaticBitmap
    val hasStaticBitmap: Boolean get() = pixels.value?.let { it.previewBlur == null } == true
    val textureReady: Boolean get() = supportsTexture && pixels.value?.let {
        texturePyramid.value?.source === it.bitmap
    } == true
    private var previous: CourseWallpaperFrame? = null
    private var previousCrop: WallpaperCropState? = null
    private var previousSize = IntSize.Zero

    fun textureFrame(): CourseWallpaperFrame? {
        val frame = pixels.value?.takeIf { it.previewBlur == null } ?: return null
        val coordinates = filtered.source.sourceCoordinates ?: return null
        val size = coordinates.size
        val dim = samplingDim()
        previous?.takeIf {
            it.bitmap === frame.bitmap && it.coordinates === coordinates && it.dim == dim &&
                previousCrop == frame.crop && previousSize == size
        }?.let { return it }
        val crop = calculateFocusCropRect(frame.bitmap.width, frame.bitmap.height,
            size.width.toFloat(), size.height.toFloat(), frame.crop)
        if (crop == Rect.Zero) return null
        // Same pixel rounding as the visible FocusCroppedBitmap.
        val pixelRect = Rect(Offset(crop.left.roundToInt().toFloat(), crop.top.roundToInt().toFloat()),
            androidx.compose.ui.geometry.Size(crop.width.roundToInt().toFloat(), crop.height.roundToInt().toFloat()))
        previousCrop = frame.crop
        previousSize = size
        return CourseWallpaperFrame(frame.bitmap, coordinates, pixelRect, dim).also { previous = it }
    }
}

private val PreparedCourseRenderOptions = BackdropRenderOptions(
    placementLayer = false,
    clipGenericOutlineInDraw = false,
)

/** Draw the already filtered source directly inside the caller's rounded clip. */
internal fun Modifier.drawPreparedCourseBackdrop(backdrop: Backdrop, redraw: () -> Any?): Modifier = drawBackdrop(
    backdrop = (backdrop as? CourseMaterialSampling)?.filtered ?: backdrop,
    shape = { RectangleShape },
    effects = {},
    highlight = null,
    shadow = null,
    onDrawBackdrop = { sample ->
        redraw()
        sample()
    },
    renderOptions = PreparedCourseRenderOptions,
)
