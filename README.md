# Galeriku

Aplikasi galeri Android buatan sendiri (Kotlin + Jetpack Compose). Membaca foto dan video langsung dari HP, tanpa internet.

## Fitur

- Grid foto + video (durasi tampil), urut tanggal, jumlah kolom 2–5
- Viewer layar penuh: geser antar foto, cubit/ketuk dua kali untuk zoom, bagikan, info file
- Pilih banyak item (tekan lama)
- Menu judul: Semua (Galeriku), Foto (hanya foto), Video, Album, Sampah; header tanggal menampilkan jumlah item per hari
- Jumlah kolom grid bisa diganti langsung dari menu titik tiga (2–5)
- Pemutar video bawaan (ExoPlayer): ketuk tengah untuk putar/jeda (tanpa tombol), ketuk dua kali di sisi untuk maju/mundur 10 detik, video otomatis diputar saat dibuka, kontrol sembunyi otomatis setelah 3 detik, kecepatan 0,5×–2×, ulang otomatis untuk video pendek, lanjut dari posisi terakhir; kalau format gagal diputar, dibuka di aplikasi lain
- Total ukuran file: tampil di header daftar (Foto, Video, Favorit, Sampah, album), di kartu album, hasil pencarian/filter, dan item yang dipilih
- Favorit
- Album buatan sendiri (buat, ganti nama, hapus, tambah/keluarkan foto) + folder bawaan perangkat
- Sampah: foto yang dihapus disembunyikan dan bisa dipulihkan; tombol "Urungkan" setelah menghapus
- Setelan hapus: **pindahkan ke sampah** atau **hapus permanen**
- Tawaran hapus permanen otomatis untuk sampah yang sudah lewat 7 / 30 / 60 hari (atau manual)
- Tema terang / gelap / AMOLED / ikut sistem
- Viewer: ketuk dua kali atau cubit untuk zoom tepat di titik jari, geser ke bawah untuk menutup, geser ke atas untuk info
- Muncul di menu "Buka dengan" untuk foto dan video dari aplikasi lain (file manager, chat, dll.)
- Album: atur urutan, ganti sampul (tekan lama album), dan reset ke bawaan kapan saja
- Pembersih WhatsApp dan Pembersih WA Bisnis (menu titik tiga, terpisah): media WhatsApp Business per jenis dan per asal (Diterima / Terkirim / Private), urut terbesar dulu, hapus permanen langsung dari sini; mode Lengkap membaca folder langsung (abaikan .nomedia: stiker, dokumen, dll.), butuh izin Akses semua file
- Cadangan: simpan/pulihkan favorit, album, sampah, urutan, sampul, dan setelan ke file JSON

## Cara mendapatkan APK (tanpa Android Studio)

1. Buat repositori baru di GitHub (boleh private).
2. Upload **seluruh isi** folder proyek ini ke repositori itu (termasuk folder `.github`).
3. Buka tab **Actions** → workflow **Build APK** akan jalan otomatis (sekitar 5–10 menit). Kalau tidak jalan, pilih workflow-nya lalu **Run workflow**.
4. Setelah hijau, buka run tersebut → bagian **Artifacts** → unduh **Galeriku-APK** (zip berisi `app-release.apk`).
5. Ekstrak zip, kirim `app-release.apk` ke HP, lalu ketuk untuk install. Android akan meminta izin "Install dari sumber tidak dikenal" untuk aplikasi yang kamu pakai membukanya (File Manager / Chrome).

## Build sendiri di komputer

Buka folder ini di Android Studio, tunggu sync, lalu **Build > Build APK(s)**. Atau lewat terminal (butuh JDK 17 + Android SDK):

```
gradle assembleDebug
```

Hasil: `app/build/outputs/apk/debug/app-release.apk`

## Catatan

- Butuh Android 11 (API 30) ke atas.
- APK yang dihasilkan adalah build release yang ditandatangani dengan `app/galeriku.keystore`, jadi update bisa menimpa versi lama.
- "Sampah" bersifat di dalam aplikasi: file asli tetap ada di HP sampai dihapus permanen, jadi aplikasi galeri lain masih bisa menampilkannya.
- Penghapusan permanen selalu memunculkan dialog konfirmasi dari Android. Itu aturan sistem, tidak bisa dilewati.
- Favorit, album, dan sampah disimpan lokal di aplikasi. Kalau aplikasi di-uninstall, data itu hilang (foto aslinya tidak).
- Filter ekstensi (jpg, webp, gif, mp4, …) di mode cari: pilih satu atau lebih, ikut menghitung jumlah dan ukuran
- GIF dan WebP animasi bergerak di penampil (ketuk tengah untuk jeda); thumbnail grid tetap diam, GIF diberi label; Info menampilkan status animasi WebP
- Pemutar video: tombol volume (default bisu, ingat pilihan selama aplikasi terbuka), ulang default mati
- Setelan: geser ke bawah di penampil (tutup) bisa dimatikan; geser ke atas bisa dimatikan lewat "Tidak ada"
- Saat memilih item, tiap header tanggal punya tombol "Pilih semua" / "Batalkan" untuk seluruh item di tanggal itu
- Judul halaman (Galeriku/Foto/Video/Album) berganti langsung saat geser antar halaman, tanpa animasi pudar
- Media per chat (Pembersih WhatsApp › Tingkat lanjut): impor ekspor chat WhatsApp (.txt atau .zip, dengan media); nama file lampiran dicocokkan dengan folder WhatsApp sehingga terlihat media milik chat mana, lengkap dengan jumlah dan ukuran, dan bisa dihapus per chat. Yang disimpan hanya nama file, bukan isi pesan
- Album: tekan lama lalu geser untuk mengatur urutan (tombol atur urutan dihapus); lepas tanpa geser = menu (ganti sampul, info, hapus album)
- Hapus album: isi album dihapus permanen dan foldernya ikut terhapus (butuh izin akses semua file untuk menghapus foldernya); album buatan sendiri bisa "hapus album saja" atau "+ isinya"
- Redup menu album kini menutup sampai dasar layar
