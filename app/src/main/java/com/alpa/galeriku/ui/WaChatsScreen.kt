package com.alpa.galeriku.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alpa.galeriku.data.WaChat
import com.alpa.galeriku.data.WaChatTotals

/** Daftar chat yang diimpor beserta hasil pencocokannya dengan folder WhatsApp. */
class WaChatsState {
    var chats by mutableStateOf<List<WaChat>>(emptyList())
    var loaded by mutableStateOf(false)
    var totals by mutableStateOf<Map<Long, WaChatTotals>>(emptyMap())
    var unknown by mutableStateOf<WaChatTotals?>(null)
    var computing by mutableStateOf(false)
}

/** Media per chat: nama file di ekspor chat dicocokkan dengan file di folder WhatsApp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaChatsScreen(
    label: String,
    state: WaChatsState,
    allFiles: Boolean,
    onBack: () -> Unit,
    onImport: () -> Unit,
    /** id chat, atau -1 untuk file yang belum terkait chat manapun. */
    onOpen: (Long) -> Unit,
    onRemove: (WaChat) -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Media per chat")
                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
                }
            },
        )

        if (!allFiles) {
            AllFilesCard()
            return@Column
        }

        val sorted = state.chats.sortedByDescending { state.totals[it.id]?.size ?: -1L }
        val unknown = state.unknown

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 16.dp + LocalBottomInset.current,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = scheme.surfaceVariant) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Cara memakai", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Di WhatsApp, buka satu chat lalu pilih ⋮ › Lainnya › Ekspor chat › Sertakan media " +
                                "(nama file media hanya tercatat kalau media disertakan). Simpan berkasnya, " +
                                "lalu impor di sini. Nama file di log dicocokkan dengan folder WhatsApp, jadi " +
                                "kamu tahu media mana milik chat itu dan bisa menghapusnya.\n\n" +
                                "Yang disimpan hanya nama file, bukan isi pesan. WhatsApp hanya mengekspor " +
                                "pesan terbaru, jadi media yang lebih lama bisa tidak terdaftar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onImport) { Text("Impor ekspor chat") }
                    }
                }
            }
            if (state.computing) {
                item {
                    Column {
                        Text(
                            "Mencocokkan dengan folder WhatsApp…",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            if (state.loaded && state.chats.isEmpty()) {
                item {
                    Text(
                        "Belum ada chat yang diimpor.",
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            items(sorted, key = { it.id }) { chat ->
                val t = state.totals[chat.id]
                ChatCard(
                    title = chat.name,
                    subtitle = if (t == null) {
                        "${fmtCount(chat.names.size)} file di log"
                    } else {
                        "${fmtCount(t.count)} dari ${fmtCount(chat.names.size)} file ditemukan"
                    },
                    size = t?.let { fmtSize(ctx, it.size) } ?: "…",
                    onClick = { onOpen(chat.id) },
                    onRemove = { onRemove(chat) },
                )
            }
            if (state.chats.isNotEmpty() && unknown != null && unknown.count > 0) {
                item {
                    ChatCard(
                        title = "Belum terkait chat manapun",
                        subtitle = "${fmtCount(unknown.count)} file yang tidak ada di log chat yang diimpor",
                        size = fmtSize(ctx, unknown.size),
                        onClick = { onOpen(-1L) },
                        onRemove = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatCard(
    title: String,
    subtitle: String,
    size: String,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = if (onRemove == null) 16.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(size, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 8.dp))
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, "Hapus dari daftar", tint = scheme.onSurfaceVariant)
                }
            }
        }
    }
}
