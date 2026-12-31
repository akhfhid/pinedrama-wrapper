<img src="desain/pinedrama-logo.png" width="112" alt="Logo PineDrama">

# PineDrama Wrapper (Android)

Aplikasi Android ringan yang membuka katalog mini drama TikTok (`tiktok.com/shortdrama`)
langsung di WebView, dengan tata letak yang disesuaikan untuk layar HP. Bukan aplikasi resmi.

- Katalog dua kolom, filter, peringkat, dan riwayat tontonan bawaan TikTok
- Pemutar layar penuh; geser atas/bawah untuk ganti episode
- Laci bawah untuk daftar episode dan komentar
- Beranda umum TikTok (`/foryou`, `/explore`) dialihkan kembali ke drama

TikTok mewajibkan login untuk menonton. Kalau aplikasi TikTok terpasang di HP yang
sama, pilih **Masuk lewat aplikasi TikTok** lalu setujui di sana; cara ini juga untuk
akun yang dibuat dengan Google. Selain itu bisa memakai nomor HP atau email.
Login Google langsung tidak tersedia karena Google menolaknya di dalam WebView.

## Tampilan v0.5.1

Rancangan tampilan baru. Kodenya sedang dikerjakan; rilis yang tersedia masih memakai tampilan lama.

| Pembuka | Buka drama |
|---|---|
| <img src="desain/gambar/animasi-pembuka.gif" width="240" alt="Tirai panggung terbuka lalu Beranda muncul"> | <img src="desain/gambar/animasi-buka-drama.gif" width="240" alt="Poster membesar menjadi halaman drama, lalu pemutar dan daftar episode"> |

| Beranda | Terang | Cari | Detail |
|---|---|---|---|
| <img src="desain/gambar/beranda-gelap.webp" width="180" alt="Beranda tema gelap"> | <img src="desain/gambar/beranda-terang.webp" width="180" alt="Beranda tema terang"> | <img src="desain/gambar/hasil-cari.webp" width="180" alt="Hasil pencarian"> | <img src="desain/gambar/detail-gelap.webp" width="180" alt="Halaman drama"> |

| Pemutar | Episode | Pilih suara | Daftarku |
|---|---|---|---|
| <img src="desain/gambar/pemutar.webp" width="180" alt="Pemutar video"> | <img src="desain/gambar/daftar-episode.webp" width="180" alt="Daftar episode"> | <img src="desain/gambar/pilih-bahasa.webp" width="180" alt="Pilihan bahasa suara"> | <img src="desain/gambar/daftarku.webp" width="180" alt="Daftar drama tersimpan"> |

Berkas asli ada di [`desain/`](desain): `PineDrama.figcraft` (layar dan animasi),
`pinedrama-logo.vectorcraft`/`.svg`/`.png` (logo), dan dua video animasi.
Poster drama pada gambar hanya contoh isi dan tetap milik pembuatnya.

## Build

    ./gradlew testDebugUnitTest assembleDebug

APK: `app/build/outputs/apk/debug/app-debug.apk`

Rilis: `./gradlew assembleRelease`. Kunci dibaca dari
`~/.android/keystores/pinedrama/keystore.properties` (`storeFile`, `storePassword`,
`keyAlias`, `keyPassword`) atau dari lokasi di env `PINEDRAMA_KEYSTORE_PROPERTIES`.
Tanpa berkas itu APK rilis tidak ditandatangani.

## Struktur

- `DramaUrls.kt`: aturan URL (dimuat, dialihkan, diblokir, dibuka di luar)
- `MainActivity.kt`: WebView, tombol kembali, layar error
- `assets/drama.js`, `drama.css`: penyesuaian tampilan. Kalau TikTok mengubah halamannya, perbaiki di sini
- `assets/codec.js`: memaksa H.264 agar video tidak membeku (dari tiktok-pc-wrapper)
