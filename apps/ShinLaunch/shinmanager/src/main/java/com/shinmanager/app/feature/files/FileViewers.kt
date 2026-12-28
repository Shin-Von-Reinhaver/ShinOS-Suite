package com.shinmanager.app.feature.files

import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.VideoView
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.SaveProblem
import com.shinmanager.app.feature.files.domain.TextFiles
import com.shinmanager.app.feature.files.domain.TextProblem

/** Penampil bawaan: teks (bisa diedit), hex (baca saja, per halaman), dan gambar. */
@Composable
fun ViewerScreen(viewer: ViewerState, vm: FilesViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        ViewerHeader(viewer, vm)
        val body = Modifier.weight(1f).fillMaxWidth()
        when (viewer) {
            is ViewerState.Text -> TextViewerBody(viewer, vm, body)
            is ViewerState.Hex -> HexViewerBody(viewer, vm, body)
            is ViewerState.Image -> ImageViewerBody(viewer, body)
            is ViewerState.Media -> MediaViewerBody(viewer, body)
            is ViewerState.Database -> DatabaseViewerBody(viewer, vm, body)
            is ViewerState.Dex -> DexViewerBody(viewer, vm, body)
            is PdfViewer -> PdfViewerBody(viewer, vm, body)
        }
    }
}

@Composable
private fun ViewerHeader(viewer: ViewerState, vm: FilesViewModel) {
    val dirty = (viewer as? ViewerState.Text)?.dirty == true
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = vm::requestCloseViewer) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = viewer.file.name + if (dirty) " *" else "",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when (viewer) {
                        is ViewerState.Text -> "TEXT"
                        is ViewerState.Hex -> "HEX"
                        is ViewerState.Image -> "IMAGE"
                        is ViewerState.Media -> "MEDIA"
                        is ViewerState.Database -> "DATABASE"
                        is ViewerState.Dex -> "DEX"
                        is PdfViewer -> "PDF"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (viewer is ViewerState.Text && viewer.doc != null) {
                Button(enabled = viewer.dirty && !viewer.saving, onClick = { vm.saveText() }) {
                    Text(stringResource(R.string.text_save))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- teks

@Composable
private fun TextViewerBody(v: ViewerState.Text, vm: FilesViewModel, modifier: Modifier) {
    val context = LocalContext.current
    when {
        v.loading -> Centered(modifier) { CircularProgressIndicator() }
        v.problem != null -> Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val text = when (v.problem) {
                TextProblem.TOO_LARGE -> stringResource(
                    R.string.text_problem_too_large,
                    Formatter.formatFileSize(context, v.problemSize),
                    Formatter.formatFileSize(context, TextFiles.DEFAULT_MAX_BYTES),
                )
                TextProblem.BINARY -> stringResource(R.string.text_problem_binary)
                TextProblem.UNREADABLE -> stringResource(R.string.text_problem_unreadable)
                TextProblem.NOT_FOUND -> stringResource(R.string.text_problem_not_found)
            }
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp)) {
                Text(text, modifier = Modifier.fillMaxWidth().padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
            if (v.problem == TextProblem.TOO_LARGE || v.problem == TextProblem.BINARY) {
                Button(onClick = { vm.openViewer(ViewerKind.HEX, v.file) }) { Text(stringResource(R.string.open_hex)) }
            }
        }
        else -> Column(modifier) {
            val doc = v.doc
            if (doc != null) {
                Text(
                    stringResource(R.string.text_info, doc.encoding.label, doc.lineEnding.label),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            SaveStatus(v, vm)
            OutlinedTextField(
                value = v.text,
                onValueChange = vm::onTextChange,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                shape = RoundedCornerShape(14.dp),
            )
        }
    }
    if (v.confirmDiscard) {
        AlertDialog(
            onDismissRequest = vm::dismissDiscard,
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_body)) },
            confirmButton = { TextButton(onClick = vm::closeViewer) { Text(stringResource(R.string.discard_confirm)) } },
            dismissButton = { TextButton(onClick = vm::dismissDiscard) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun SaveStatus(v: ViewerState.Text, vm: FilesViewModel) {
    val problem = v.saveProblem
    when {
        problem != null -> Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(saveProblemRes(problem)), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                when (problem) {
                    SaveProblem.CONFLICT ->
                        TextButton(onClick = { vm.saveText(force = true) }) { Text(stringResource(R.string.save_overwrite)) }
                    SaveProblem.UNMAPPABLE ->
                        TextButton(onClick = vm::switchTextToUtf8) { Text(stringResource(R.string.save_as_utf8)) }
                    else -> Unit
                }
            }
        }
        v.saved -> Surface(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(
                stringResource(R.string.text_saved),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@StringRes
private fun saveProblemRes(problem: SaveProblem): Int = when (problem) {
    SaveProblem.CONFLICT -> R.string.save_conflict
    SaveProblem.READ_ONLY -> R.string.save_read_only
    SaveProblem.UNMAPPABLE -> R.string.save_unmappable
    SaveProblem.IO_ERROR -> R.string.save_io
}

// ---------------------------------------------------------------- hex

@Composable
private fun HexViewerBody(v: ViewerState.Hex, vm: FilesViewModel, modifier: Modifier) {
    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.hex_info, v.offset, v.size),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { vm.hexPage(-1) }) { Text(stringResource(R.string.hex_prev)) }
            TextButton(onClick = { vm.hexPage(1) }) { Text(stringResource(R.string.hex_next)) }
        }
        when {
            v.loading -> Centered(Modifier.fillMaxSize()) { CircularProgressIndicator() }
            v.failed -> Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(12.dp)) {
                Text(stringResource(R.string.hex_failed), Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
            else -> Box(
                Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState()),
            ) {
                Column(Modifier.padding(horizontal = 8.dp)) {
                    v.lines.forEach { line ->
                        Text(line, fontFamily = FontFamily.Monospace, fontSize = 10.sp, softWrap = false)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- gambar

@Composable
private fun ImageViewerBody(v: ViewerState.Image, modifier: Modifier) {
    val bitmap = v.bitmap
    when {
        v.loading -> Centered(modifier) { CircularProgressIndicator() }
        v.failed || bitmap == null -> Centered(modifier) { Text(stringResource(R.string.image_failed)) }
        else -> Column(modifier) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = v.file.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 8f)
                                offset = if (scale == 1f) Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                )
            }
            v.meta?.let { meta ->
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        stringResource(R.string.image_info, meta.width, meta.height),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    meta.camera?.let { Text(stringResource(R.string.exif_camera, it), style = MaterialTheme.typography.bodySmall) }
                    meta.date?.let { Text(stringResource(R.string.exif_date, it), style = MaterialTheme.typography.bodySmall) }
                    if (meta.exposure != null || meta.aperture != null) {
                        Text(
                            stringResource(R.string.exif_exposure, meta.exposure ?: "-", meta.aperture ?: "-"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (meta.hasLocation) {
                        Text(stringResource(R.string.exif_location), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                        Text(stringResource(R.string.image_reset))
                    }
                }
            }
        }
    }
}


@Composable
private fun MediaViewerBody(v: ViewerState.Media, modifier: Modifier) {
    val context = LocalContext.current
    if (v.isVideo) {
        val video = remember(v.file) {
            VideoView(context).apply {
                setVideoPath(v.file.absolutePath)
                setMediaController(MediaController(context))
            }
        }
        DisposableEffect(video) {
            onDispose { video.stopPlayback() }
        }
        AndroidView(factory = { video }, modifier = modifier.fillMaxSize())
    } else {
        val player = remember(v.file) { MediaPlayer() }
        var prepared by remember(v.file) { mutableStateOf(false) }
        var playing by remember(v.file) { mutableStateOf(false) }
        var failed by remember(v.file) { mutableStateOf(false) }
        DisposableEffect(player) {
            player.setOnPreparedListener { prepared = true }
            player.setOnCompletionListener { playing = false }
            try {
                player.setDataSource(v.file.absolutePath)
                player.prepareAsync()
            } catch (_: Exception) {
                failed = true
            }
            onDispose {
                runCatching { if (player.isPlaying) player.stop() }
                player.release()
            }
        }
        Column(
            modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(v.file.name, style = MaterialTheme.typography.titleMedium)
            when {
                failed -> Text(stringResource(R.string.media_failed))
                !prepared -> CircularProgressIndicator()
                else -> Button(onClick = {
                    if (player.isPlaying) {
                        player.pause()
                        playing = false
                    } else {
                        player.start()
                        playing = true
                    }
                }) {
                    Text(stringResource(if (playing) R.string.media_pause else R.string.media_play))
                }
            }
            if (!prepared && !failed) Text(stringResource(R.string.media_loading))
        }
    }
}

// ---------------------------------------------------------------- PDF

@Composable
private fun PdfViewerBody(v: PdfViewer, vm: FilesViewModel, modifier: Modifier) {
    val bitmap = v.bitmap
    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
            when {
                v.loading -> CircularProgressIndicator()
                v.failed || bitmap == null -> Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.pdf_failed), Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
                else -> {
                    var scale by remember(v.page) { mutableFloatStateOf(1f) }
                    var offset by remember(v.page) { mutableStateOf(Offset.Zero) }
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = v.file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(v.page) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 6f)
                                    offset = if (scale == 1f) Offset.Zero else offset + pan
                                }
                            }
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                    )
                }
            }
        }
        if (v.pageCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(enabled = v.page > 0, onClick = { vm.pdfPage(-1) }) {
                    Text(stringResource(R.string.hex_prev))
                }
                Text(stringResource(R.string.pdf_page, v.page + 1, v.pageCount))
                TextButton(enabled = v.page < v.pageCount - 1, onClick = { vm.pdfPage(1) }) {
                    Text(stringResource(R.string.hex_next))
                }
            }
        }
    }
}

@Composable
private fun Centered(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) { content() }
}
