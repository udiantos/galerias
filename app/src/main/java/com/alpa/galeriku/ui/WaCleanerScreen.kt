package com.alpa.galeriku.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.WaCategory
import java.text.NumberFormat

/** Yang dibuka dari pembersih: satu jenis media ([sub] = null berarti semua asal) atau satu kelompok. */
class WaRef(val category: String, val sub: String?)

private fun fmtCount(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** Ringkasan media WhatsApp Business per jenis, dengan rincian Diterima / Terkirim / Private. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaCleanerScreen(vm: GalleryViewModel, onBack: () -> Unit, onOpen: (WaRef) -> Unit) {
    val ctx = LocalContext.current
    val cats = vm.waBusiness
    val totalSize = cats.sumOf { it.size }
    val totalCount = cats.sumOf { it.count }
    val scheme = MaterialTheme.colorScheme
    val palette = listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.error, scheme.outline)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Pembersih WhatsApp")
                    Text(
                        "WhatsApp Business",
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

        when {
            !vm.loaded -> Text(
                "Memuat…",
                modifier = Modifier.padding(16.dp),
                color = scheme.onSurfaceVariant,
            )
            cats.isEmpty() -> Text(
                "Belum ada foto atau video WhatsApp Business yang ditemukan.",
                modifier = Modifier.padding(16.dp),
                color = scheme.onSurfaceVariant,
            )
            else -> LazyColumn(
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
                            Text(fmtSize(ctx, totalSize), style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "${fmtCount(totalCount)} foto dan video",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            // Porsi ukuran tiap jenis media.
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                            ) {
                                cats.forEachIndexed { i, c ->
                                    Box(
                                        Modifier
                                            .weight(c.size.coerceAtLeast(1L).toFloat())
                                            .fillMaxHeight()
                                            .background(palette[i % palette.size])
                                    )
                                }
                            }
                        }
                    }
                }
                itemsIndexed(cats, key = { _, c -> c.key }) { i, cat ->
                    CategoryCard(cat, palette[i % palette.size], onOpen)
                }
                item {
                    Text(
                        "Yang tampil hanya foto dan video yang dikenali Android. Dokumen, pesan suara, " +
                            "audio, dan folder yang disembunyikan WhatsApp tidak ikut terhitung.\n\n" +
                            "Menghapus dari sini menghapus file aslinya. Di chat WhatsApp, media itu " +
                            "akan tampil sebagai tidak tersedia lagi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(cat: WaCategory, dot: Color, onOpen: (WaRef) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(WaRef(cat.key, null)) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(cat.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${fmtCount(cat.count)} item",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(fmtSize(ctx, cat.size), style = MaterialTheme.typography.titleSmall)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
            // Rincian asal hanya kalau ada lebih dari satu (misalnya Diterima dan Terkirim).
            if (cat.groups.size > 1) {
                cat.groups.forEach { g ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(WaRef(cat.key, g.subKey)) }
                            .padding(start = 38.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            g.subLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${fmtCount(g.count)} item · ${fmtSize(ctx, g.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
