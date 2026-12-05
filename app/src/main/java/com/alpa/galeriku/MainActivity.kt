package com.alpa.galeriku

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alpa.galeriku.data.ExternalRequest
import com.alpa.galeriku.ui.GalleryRoot
import com.alpa.galeriku.ui.GalleryTheme

class MainActivity : ComponentActivity() {

    /** Terisi kalau dibuka dari aplikasi lain lewat "Buka dengan". */
    private var external by mutableStateOf<ExternalRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) external = parseExternal(intent)
        setContent {
            val vm: GalleryViewModel = viewModel()
            GalleryTheme(vm.settings.theme) {
                GalleryRoot(
                    vm = vm,
                    external = external,
                    // Selesai melihat: tutup, supaya kembali ke aplikasi asal.
                    onExternalDone = { finish() },
                )
            }
        }
    }

    private fun parseExternal(i: Intent?): ExternalRequest? {
        if (i?.action != Intent.ACTION_VIEW) return null
        val uri = i.data ?: return null
        return ExternalRequest(uri, i.type)
    }
}
