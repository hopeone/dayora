package com.hopeone.myjournal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.hopeone.myjournal.R
import com.hopeone.myjournal.data.PhotoFile
import java.io.File

@Composable
internal fun JournalPhotoImage(
    photo: PhotoFile,
    modifier: Modifier = Modifier,
    description: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val filesDir = LocalContext.current.filesDir
    val file = remember(filesDir, photo.relativePath) { File(filesDir, photo.relativePath) }
    var failed by remember(file) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        // Coil은 화면에 필요한 크기로 로컬 사진을 비동기 디코딩한다.
        AsyncImage(
            model = file,
            contentDescription = description,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            onError = { failed = true },
            onSuccess = { failed = false },
        )
        if (failed) Text(stringResource(R.string.photo_unavailable), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun PhotoViewer(photo: PhotoFile, onClose: () -> Unit) {
    var scale by remember(photo.id) { mutableFloatStateOf(1f) }
    var offset by remember(photo.id) { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f).clipToBounds()
                        .pointerInput(photo.id) {
                            detectTapGestures(onDoubleTap = {
                                scale = if (scale > 1f) 1f else 2f
                                offset = Offset.Zero
                            })
                        }
                        .pointerInput(photo.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                val maxX = size.width * (scale - 1f) / 2f
                                val maxY = size.height * (scale - 1f) / 2f
                                val moved = offset + pan
                                offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
                            }
                        },
                ) {
                    JournalPhotoImage(
                        photo = photo,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                        description = stringResource(R.string.attached_photo),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}
