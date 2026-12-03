package com.startinsnow.gpstracker.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.data.db.TrackEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 網站「紀錄管理」刪除了先前從這支手機上傳的紀錄，但手機上還留著：
 * 絕不自動刪除，由使用者決定「保留在手機」（預設安全操作）或「從手機移除」（需二次確認）。
 */
@Composable
fun DeletedOnWebCard(
    tracks: List<TrackEntity>,
    onRemove: () -> Unit,
    onKeep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    val sortedTracks = remember(tracks) { tracks.sortedByDescending { it.startTimeMs } }
    var confirmRemove by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        val fg = MaterialTheme.colorScheme.onErrorContainer
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.web_deleted_title, tracks.size),
                style = MaterialTheme.typography.titleMedium,
                color = fg
            )
            Text(
                stringResource(R.string.web_deleted_body),
                style = MaterialTheme.typography.bodyMedium,
                color = fg.copy(alpha = 0.88f)
            )
            sortedTracks.take(5).forEach { t ->
                Text(
                    "• ${dateFormat.format(Date(t.startTimeMs))}  ${"%.2f".format(t.distanceMeters / 1000.0)} km",
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.85f)
                )
            }
            if (tracks.size > 5) {
                Text(
                    stringResource(R.string.web_deleted_more, tracks.size - 5),
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.85f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onKeep,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.web_deleted_keep)) }
                OutlinedButton(
                    onClick = { confirmRemove = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.web_deleted_remove)) }
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.deleted_web_confirm_title)) },
            text = { Text(stringResource(R.string.deleted_web_confirm_body, tracks.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRemove = false
                        onRemove()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.web_deleted_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
