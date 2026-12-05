# Galeriku

Aplikasi galeri Android buatan sendiri (Kotlin + Jetpack Compose). Membaca foto dan video langsung dari HP, tanpa internet. Butuh Android 11 (API 30) ke atas.

## Fitur

**Galeri**
- Grid foto + video (durasi tampil), urut tanggal, jumlah kolom 2–5 (diganti dari menu titik tiga)
- Menu judul: Semua (Galeriku), Foto, Video, Album, Sampah; header tanggal menampilkan jumlah item per hari
- Pilih banyak item (tekan lama); tiap header tanggal punya tombol "Pilih semua" / "Batalkan"
- Total ukuran file tampil di header daftar, kartu album, hasil pencarian/filter, dan item yang dipilih
- Info foto/video dan info album tampil di panel berukuran tetap (4:5, sedikit transparan); isi yang panjang bisa digulir
- Ringkasan media (menu titik tiga, atau ketuk kartu jumlah/ukuran di halaman Semua): total, stack bar Foto / Screenshot / GIF / Video (ukuran atau jumlah), ruang perangkat, saran pembersihan, format, folder terbesar, item per bulan, file terbesar, dan rekor waktu
- Aktivitas (dari Ringkasan media): tab Masuk (item baru hari ini, 7 hari, 30 hari, berdasarkan tanggal ditambahkan) dan tab Dihapus (riwayat penghapusan: ke sampah, permanen, pembersih, dan dihapus di luar Galeriku). Riwayat disimpan di aplikasi (maks. 500 catatan / 90 hari) dan ikut Cadangan
- Pencarian dengan filter ekstensi (jpg, webp, gif, mp4, …), ikut menghitung jumlah dan ukuran
- Favorit
- Tema terang / gelap / AMOLED / ikut sistem
- Muncul di menu "Buka dengan" untuk foto dan video dari aplikasi lain

**Penampil**
- Layar penuh: geser antar foto, cubit atau ketuk dua kali untuk zoom tepat di titik jari, bagikan, info file
- Geser ke bawah untuk menutup, geser ke atas untuk info (keduanya bisa dimatikan di Setelan)
- GIF dan WebP animasi bergerak di penampil (ketuk tengah untuk jeda); thumbnail grid tetap diam, GIF diberi label

**Pemutar video** (ExoPlayer)
- Ketuk tengah untuk putar/jeda, ketuk dua kali di sisi untuk maju/mundur 10 detik
- Otomatis diputar saat dibuka, kontrol sembunyi setelah 3 detik, kecepatan 0,5×–2×
- Tombol volume (default bisu), ulang otomatis untuk video pendek, lanjut dari posisi terakhir
- Kalau format gagal diputar, dibuka di aplikasi lain

**Album**
- Album buatan sendiri (buat, ganti nama, hapus, tambah/keluarkan foto) + folder bawaan perangkat
- Tekan lama album untuk menu (ganti sampul, info, hapus album)
- Atur urutan: ikon urut di pojok kanan atas > Atur urutan, lalu tekan sebentar dan geser album ke posisi baru; ketuk Selesai kalau sudah; tombol Reset di bilah atas mengembalikan urutan bawaan
- Tarik layar ke bawah di halaman Album untuk memuat ulang (dimatikan selama mode Atur urutan)
- Hapus album: isi album dihapus permanen dan foldernya ikut terhapus. Album buatan sendiri bisa "hapus album saja" atau "+ isinya"

**Sampah dan penghapusan**
- Setelan hapus: pindahkan ke sampah atau hapus permanen
- Foto di sampah disembunyikan dan bisa dipulihkan; ada tombol "Urungkan" setelah menghapus
- Tawaran hapus permanen otomatis untuk sampah yang lewat 7 / 30 / 60 hari (atau manual)

**Pembersih WhatsApp** (menu titik tiga; WhatsApp dan WA Bisnis terpisah)
- Media per jenis dan per asal (Diterima / Terkirim / Private), urut terbesar dulu, hapus permanen langsung dari sini
- Mode Lengkap membaca folder langsung (abaikan `.nomedia`: stiker, dokumen, dll.)
- Media per chat (Tingkat lanjut): impor ekspor chat WhatsApp (`.txt` atau `.zip`). Nama file lampiran dicocokkan dengan folder WhatsApp, sehingga terlihat media milik chat mana, lengkap dengan jumlah dan ukuran, dan bisa dihapus per chat. Yang disimpan hanya nama file, bukan isi pesan

**Cadangan**
- Simpan/pulihkan favorit, album, sampah, urutan, sampul, dan setelan ke file JSON

## Izin

- Saat pertama dibuka, aplikasi hanya meminta akses foto dan video.
- **Akses semua file** diminta hanya saat dibutuhkan, yaitu untuk mode Lengkap Pembersih WhatsApp dan untuk menghapus folder album. Izin ini tidak memenuhi syarat untuk Google Play, jadi aplikasi ini ditujukan untuk dipasang langsung (sideload).
- Penghapusan permanen lewat jalur biasa selalu memunculkan dialog konfirmasi dari Android. Itu aturan sistem.

## Cara mendapatkan APK (tanpa Android Studio)

1. Buat repositori baru di GitHub (disarankan **private**, lihat bagian Penandatanganan).
2. Upload **seluruh isi** folder proyek ini, termasuk folder `.github`.
3. Buka tab **Actions**. Workflow **Build APK** jalan otomatis (sekitar 5–10 menit). Kalau tidak, pilih workflow-nya lalu **Run workflow**.
4. Setelah hijau, buka **Releases** di halaman repositori, lalu unduh `Galeriku.apk` dari rilis terbaru (`build-N`).
5. Kirim APK ke HP dan ketuk untuk install. Android akan meminta izin "Install dari sumber tidak dikenal" untuk aplikasi yang membukanya (File Manager / Chrome).

**Update berikutnya:** upload satu file `.zip` dari Claude ke folder `incoming/` (Add file > Upload files). Workflow mengekstrak isinya ke proyek, membuild APK, dan menerbitkan Release baru. File zip dihapus otomatis setelah diterapkan.

## Build sendiri di komputer

Buka folder ini di Android Studio, tunggu sync, lalu **Build > Build APK(s)**. Atau lewat terminal (butuh JDK 17, Android SDK, dan Gradle 8.9):

```
gradle assembleDebug
```

Hasil: `app/build/outputs/apk/debug/app-debug.apk`

## Penandatanganan

Build release ditandatangani dengan `app/galeriku.keystore` (password ada di `app/build.gradle.kts`), supaya update selalu bisa menimpa versi lama. Karena kunci ini ada di repositori, **jangan jadikan repositori public** tanpa memindahkan keystore dan password ke GitHub Secrets, dan jangan ganti kuncinya kalau masih mau update aplikasi yang sudah terpasang.

Nomor versi (`versionCode`) mengikuti nomor run GitHub Actions. Kalau repositori dibuat ulang, nomornya kembali ke 1 dan APK baru tidak bisa menimpa yang sudah terpasang.

## Catatan

- "Sampah" bersifat di dalam aplikasi: file asli tetap ada di HP sampai dihapus permanen, jadi aplikasi galeri lain masih bisa menampilkannya.
- Favorit, album, dan sampah disimpan lokal di aplikasi. Kalau aplikasi di-uninstall, data itu hilang (foto aslinya tidak). Pakai fitur Cadangan untuk menyimpannya.
