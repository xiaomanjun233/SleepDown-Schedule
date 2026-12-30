package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperCropState
import com.xiaomanjun.sleepdownschedule.core.wallpaper.calculateFocusCropRect
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.ui.controls.WallpaperGestureCanvas
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Circular avatar crop dialog for Campus Life user profile customization.
 * Saves a 512x512 circular PNG into `filesDir/campus/avatars/`.
 */
@Composable
internal fun CampusAvatarCropDialog(
    uri: Uri,
    show: Boolean,
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var crop by remember(uri) { mutableStateOf(WallpaperCropState()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember(uri) { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            loadWallpaperSource(context.applicationContext, uri, 2048).bitmap
        }
        if (bitmap == null) {
            error = context.getString(R.string.campus_profile_avatar_read_failed)
        }
    }

    SleepDownPickerDialog(
        show = show,
        title = stringResource(R.string.campus_profile_crop_avatar),
        config = config,
        onDismissRequest = { if (!saving) onDismiss() },
        onDismissFinished = onDismissFinished,
        scrollableContent = true,
        actions = listOf(
            LiquidAlertAction(
                label = stringResource(R.string.ui_cancel),
                style = LiquidAlertActionStyle.Cancel,
                enabled = !saving,
                onClick = onDismiss,
            ),
            LiquidAlertAction(
                label = stringResource(if (saving) R.string.campus_profile_saving else R.string.ui_done),
                style = LiquidAlertActionStyle.Primary,
                enabled = bitmap != null && !saving,
                dismissOnClick = false,
                onClick = {
                    val source = bitmap
                    if (source != null && !saving) {
                        saving = true
                        scope.launch {
                            try {
                                val path = withContext(Dispatchers.IO) {
                                    val directory = CampusCacheStore.avatarDir(context)
                                    val destination = File.createTempFile("avatar-", ".png", directory)
                                    val output = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                                    try {
                                        val rect = calculateFocusCropRect(source.width, source.height, 512f, 512f, crop)
                                        Canvas(output).apply {
                                            clipPath(android.graphics.Path().apply {
                                                addCircle(256f, 256f, 256f, android.graphics.Path.Direction.CW)
                                            })
                                            drawBitmap(
                                                source,
                                                null,
                                                RectF(rect.left, rect.top, rect.right, rect.bottom),
                                                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                                            )
                                        }
                                        destination.outputStream().use {
                                            check(output.compress(Bitmap.CompressFormat.PNG, 100, it))
                                        }
                                        destination.absolutePath
                                    } catch (failure: Exception) {
                                        destination.delete()
                                        throw failure
                                    } finally {
                                        output.recycle()
                                    }
                                }
                                onSaved(path)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                error = context.getString(R.string.campus_profile_avatar_save_failed)
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 216.dp)
                    .fillMaxWidth(0.72f)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val source = bitmap
                if (source != null) {
                    WallpaperGestureCanvas(
                        bitmap = source,
                        cropState = crop,
                        enabled = show && !saving,
                        onCropChange = { crop = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (error == null) {
                    CircularProgressIndicator()
                }
            }
        }
        Text(
            text = error ?: stringResource(R.string.campus_profile_crop_avatar_hint),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
