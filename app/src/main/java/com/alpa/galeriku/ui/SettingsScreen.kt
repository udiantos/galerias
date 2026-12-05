package com.alpa.galeriku.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alpa.galeriku.GalleryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: GalleryViewModel, onBack: (() -> Unit)? = null) {
    val s = vm.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val json = vm.exportBackup()
                    val out = ctx.contentResolver.openOutputStream(uri, "wt")
                        ?: return@withContext false
                    out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    true
                } catch (e: Exception) {
                    false
                }
            }
            toast(if (ok) "Cadangan disimpan" else "Gagal menyimpan cadangan")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            if (!vm.loaded) {
                toast("Tunggu galeri selesai dimuat, lalu coba lagi")
                return@launch
            }
            try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IOException("tidak bisa membaca file")
                }
                val skipped = vm.importBackup(text)
                toast(
                    "Cadangan dipulihkan" +
                        if (skipped > 0) " ($skipped item tidak ditemukan di perangkat ini)" else ""
                )
            } catch (e: Exception) {
                toast("File cadangan tidak valid")
            }
        }
    }

    val version = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        } catch (e: Exception) {
            null
        } ?: ""
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Setelan") },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
                    }
                }
            },
        )

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader("Saat menghapus foto")
            RadioRow(
                title = "Pindahkan ke sampah",
                description = "Foto disembunyikan dari galeri ini dan bisa dipulihkan kapan saja. " +
                    "File aslinya baru terhapus saat kamu menghapus permanen. " +
                    "Aplikasi galeri lain masih bisa menampilkannya.",
                selected = !s.permanentDelete,
            ) { vm.updateSettings { it.copy(permanentDelete = false) } }
            RadioRow(
                title = "Hapus permanen",
                description = "File langsung dihapus dari perangkat dan tidak bisa dipulihkan. " +
                    "Android akan meminta konfirmasi setiap kali.",
                selected = s.permanentDelete,
            ) { vm.updateSettings { it.copy(permanentDelete = true) } }

            SectionHeader("Sampah")
            Text(
                "Tawarkan hapus permanen otomatis setelah",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            ChipRow(
                options = listOf("7 hari" to 7, "30 hari" to 30, "60 hari" to 60, "Manual" to 0),
                selectedValue = s.trashDays,
            ) { v -> vm.updateSettings { it.copy(trashDays = v) } }
            Text(
                "Aturan Android mewajibkan konfirmasi untuk menghapus file, jadi saat aplikasi " +
                    "dibuka dan ada item yang sudah lewat batas, kamu akan ditanya dulu.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Tampilan")
            Text(
                "Kolom per baris",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            ChipRow(
                options = listOf("2" to 2, "3" to 3, "4" to 4, "5" to 5),
                selectedValue = s.columns,
            ) { v -> vm.updateSettings { it.copy(columns = v) } }
            Text(
                "Tema",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            ChipRow(
                options = listOf("Ikut sistem" to 0, "Terang" to 1, "Gelap" to 2, "AMOLED" to 3),
                selectedValue = s.theme,
            ) { v -> vm.updateSettings { it.copy(theme = v) } }
            Text(
                "AMOLED memakai hitam pekat di semua layar, hemat baterai di layar OLED.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Urutan foto")
            ChipRow(
                options = listOf("Tanggal" to 0, "Nama" to 1, "Ukuran" to 2),
                selectedValue = s.sortBy,
            ) { v -> vm.updateSettings { it.copy(sortBy = v) } }
            Spacer(Modifier.padding(top = 8.dp))
            ChipRow(
                options = listOf("Menurun (terbaru/terbesar/Z-A)" to 0, "Menaik" to 1),
                selectedValue = if (s.sortAsc) 1 else 0,
            ) { v -> vm.updateSettings { it.copy(sortAsc = v == 1) } }
            Text(
                "Header tanggal hanya muncul saat diurutkan berdasarkan tanggal.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Latar penampil foto")
            ChipRow(
                options = listOf("Hitam" to 0, "Putih" to 1),
                selectedValue = s.viewerBg,
            ) { v -> vm.updateSettings { it.copy(viewerBg = v) } }
            Text(
                "Berguna untuk PNG transparan. Di penampil juga ada tombol cepat di pojok kanan atas.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Album")
            Text(
                "Urutan diatur dengan menekan lama album lalu menggesernya; sampul lewat menu tekan lama. Di sini kamu bisa mengembalikan semuanya ke bawaan.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val confirmResetCovers = remember { androidx.compose.runtime.mutableStateOf(false) }
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { vm.resetAlbumOrder() },
                    enabled = vm.albumOrder.isNotEmpty(),
                ) { Text("Reset urutan") }
                TextButton(
                    onClick = { confirmResetCovers.value = true },
                    enabled = vm.albumCovers.isNotEmpty(),
                ) { Text("Reset semua sampul") }
            }
            if (confirmResetCovers.value) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmResetCovers.value = false },
                    title = { Text("Reset semua sampul?") },
                    text = { Text("Semua sampul yang kamu pilih sendiri dikembalikan ke sampul otomatis. Foto tidak berubah.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmResetCovers.value = false
                            vm.resetAlbumCovers()
                        }) { Text("Reset") }
                    },
                    dismissButton = { TextButton(onClick = { confirmResetCovers.value = false }) { Text("Batal") } },
                )
            }

            SectionHeader("Cadangan data")
            Text(
                "Simpan favorit, album, isi sampah, urutan dan sampul album, serta setelan ke satu file. " +
                    "Foto aslinya tidak ikut disalin. Saat dipulihkan, favorit, album, dan sampah " +
                    "digabung dengan data yang ada; setelan, urutan, dan sampul dari file menggantikan.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = {
                    exportLauncher.launch("galeriku-cadangan-${LocalDate.now()}.json")
                }) { Text("Simpan ke file") }
                OutlinedButton(onClick = {
                    importLauncher.launch(arrayOf("*/*"))
                }) { Text("Pulihkan dari file") }
            }

            SectionHeader("Tentang")
            Text(
                "Galeriku $version\nTidak ada data yang dikirim ke internet. Semua favorit, album, dan " +
                    "sampah disimpan di perangkatmu saja.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Geser ke atas di penampil")
            ChipRow(
                options = listOf(
                    "Info" to 0, "Hapus" to 1, "Favorit" to 2,
                    "Bagikan" to 3, "Album" to 4, "Tidak ada" to 5,
                ),
                selectedValue = s.viewerSwipeUp,
            ) { v -> vm.updateSettings { it.copy(viewerSwipeUp = v) } }
            Text(
                "Aksi saat foto atau video digeser ke atas. Pilih \"Tidak ada\" untuk menonaktifkannya.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Geser ke bawah di penampil")
            ChipRow(
                options = listOf("Tutup penampil" to 1, "Tidak ada" to 0),
                selectedValue = if (s.viewerSwipeDownClose) 1 else 0,
            ) { v -> vm.updateSettings { it.copy(viewerSwipeDownClose = v == 1) } }
            Text(
                "Matikan kalau penampil sering tertutup tanpa sengaja. Tombol kembali tetap bisa dipakai.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun RadioRow(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChipRow(options: List<Pair<String, Int>>, selectedValue: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (label, value) ->
            FilterChip(
                selected = selectedValue == value,
                onClick = { onSelect(value) },
                label = { Text(label) },
            )
        }
    }
}
