package com.startinsnow.healthtracker.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface PhotoLoadState {
    data object Loading : PhotoLoadState
    data class Loaded(val bitmap: Bitmap) : PhotoLoadState
    data object Failed : PhotoLoadState
}

/** 放大檢視紀錄上保存的原始照片（血糖機畫面），供回頭核對數值。 */
@Composable
fun PhotoViewDialog(path: String, onClose: () -> Unit) {
    val state by produceState<PhotoLoadState>(initialValue = PhotoLoadState.Loading, path) {
        val bmp = withContext(Dispatchers.IO) { decodeThumbnail(path, 1600) }
        value = if (bmp != null) PhotoLoadState.Loaded(bmp) else PhotoLoadState.Failed
    }
    DisposableEffect(state) {
        val bmp = (state as? PhotoLoadState.Loaded)?.bitmap
        onDispose { if (bmp != null && !bmp.isRecycled) bmp.recycle() }
    }
    AlertDialog(
        onDismissRequest = onClose,
        text = {
            when (val s = state) {
                PhotoLoadState.Loading -> Text("載入照片…")
                PhotoLoadState.Failed -> Text("無法載入照片（檔案可能已遺失或損毀）。")
                is PhotoLoadState.Loaded -> Image(
                    bitmap = s.bitmap.asImageBitmap(),
                    contentDescription = "血糖機照片",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("關閉") } },
    )
}
