package com.alpa.galeriku.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.alpa.galeriku.data.FileKinds
import com.alpa.galeriku.data.thumbRequest
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.MediaItem

/** Kumpulan aksi yang dipakai bersama oleh semua layar. */
class GalleryActions(
    val open: (items: List<MediaItem>, index: Int, trash: Boolean) -> Unit,
    val delete: (List<MediaItem>) -> Unit,
    val deleteForever: (List<MediaItem>) -> Unit,
    val addToAlbum: (List<MediaItem>) -> Unit,
    val move: (List<MediaItem>) -> Unit,
    val copy: (List<MediaItem>) -> Unit,
    val rename: (MediaItem) -> Unit,
)

class AlbumRef(val name: String, val custom: Boolean)

/** [external] = file dibuka dari aplikasi lain (Buka dengan): hanya bagikan dan info. */
class ViewerRequest(
    val items: List<MediaItem>,
    val index: Int,
    val trash: Boolean,
    val external: Boolean = false,
    /** Dibuka dari pembersih: hapus selalu permanen supaya ruangnya benar-benar bebas. */
    val permanent: Boolean = false,
)

/** Ukuran file ringkas, misalnya "45,3 GB". Sama dengan format di dialog Info. */
fun fmtSize(ctx: android.content.Context, bytes: Long): String =
    android.text.format.Formatter.formatShortFileSize(ctx, bytes)

fun fmtDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Thumb(
    item: MediaItem,
    favorite: Boolean,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    /** Kalau diisi, ukuran file ditampilkan sebagai lencana di pojok kanan atas (mode pembersih). */
    sizeText: String? = null,
) {
    Box(
        Modifier
            .aspectRatio(1f)
            .clickable(onClick = onClick)
    ) {
        val ctx = LocalContext.current
        val request = remember(item.id) { thumbRequest(ctx, item, 256) }
        val imageModifier = if (selected) {
            Modifier
                .fillMaxSize()
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
        } else {
            Modifier.fillMaxSize()
        }
        if (item.id < 0 && !FileKinds.isMedia(item.name)) {
            // File non-media dari mode lengkap (dokumen, .was, dll.): kotak dengan ekstensi dan nama.
            Column(
                imageModifier
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    FileKinds.extOf(item.name).uppercase().take(5).ifEmpty { "FILE" },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    item.name,
                    fontSize = 9.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )
        }

        if (item.isVideo) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(12.dp), tint = Color.White)
                if (item.durationMs > 0) {
                    Text(fmtDuration(item.durationMs), color = Color.White, fontSize = 11.sp)
                }
            }
        }

        // Label GIF cukup dari ekstensi, jadi tidak ada pembacaan file tambahan saat scroll.
        if (!item.isVideo && FileKinds.extOf(item.name) == "gif") {
            Text(
                "GIF",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }

        if (sizeText != null) {
            Text(
                sizeText,
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }

        if (favorite && !selecting) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(12.dp), tint = Color.White)
            }
        }

        if (selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Black.copy(alpha = 0.35f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = Color.White)
                }
            }
        }
    }
}

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmText: String = "Simpan",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    label: String = "Nama album",
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(label) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) { Text(confirmText) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** Dialog pilih album untuk menambahkan foto. onDone(pesan) dipanggil saat selesai/batal (pesan null = batal). */
@Composable
fun AlbumPickerDialog(
    vm: GalleryViewModel,
    items: List<MediaItem>,
    onDone: (String?) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        NameDialog(
            title = "Album baru",
            initial = "",
            confirmText = "Buat",
            onConfirm = { name ->
                vm.addToAlbum(name, items)
                onDone("Ditambahkan ke \"$name\"")
            },
            onDismiss = { creating = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Tambahkan ke album") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (vm.albums.isEmpty()) {
                    Text(
                        "Belum ada album. Buat yang baru dulu.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                vm.albums.keys.forEach { name ->
                    Text(
                        name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.addToAlbum(name, items)
                                onDone("Ditambahkan ke \"$name\"")
                            }
                            .padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { creating = true }) { Text("Album baru") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Batal") } },
    )
}


/**
 * Tempat menggambar lapisan layar penuh (misalnya menu album) di akar aplikasi, di atas semua halaman,
 * supaya redupnya menutup seluruh layar tanpa jendela Dialog terpisah.
 */
class OverlayHost {
    private val state = androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
    var content: (@Composable () -> Unit)?
        get() = state.value
        set(value) {
            state.value = value
        }
}

val LocalOverlayHost = androidx.compose.runtime.staticCompositionLocalOf<OverlayHost?> { null }


/**
 * Panel info dengan ukuran tetap (lebar : tinggi = 4 : 5). Isi yang panjang bisa digulir di dalamnya,
 * dan hanya bentuk panelnya yang sedikit transparan (90%), teksnya tetap jelas.
 */
@Composable
fun InfoSheetDialog(
    title: String,
    onDismiss: () -> Unit,
    extraAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth(0.88f)
                .aspectRatio(4f / 5f),
        ) {
            Column(Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 12.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    extraAction?.invoke()
                    TextButton(onClick = onDismiss) { Text("Tutup") }
                }
            }
        }
    }
}
