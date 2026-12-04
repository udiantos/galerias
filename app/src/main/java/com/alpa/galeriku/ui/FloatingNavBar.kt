package com.alpa.galeriku.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ruang kosong yang perlu disisakan di bawah daftar agar item terakhir tidak tertutup
 * (sekarang hanya tinggi bilah navigasi sistem, karena bar bawah sudah dihapus).
 */
val LocalBottomInset = compositionLocalOf<Dp> { 0.dp }
