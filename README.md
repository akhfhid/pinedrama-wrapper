<img src="desain/pinedrama-logo.png" width="112" alt="Logo PineDrama">

# PineDrama Wrapper (Android)

Aplikasi Android ringan untuk menonton mini drama TikTok (`tiktok.com/shortdrama`) dengan
tampilan sendiri yang enak dipakai di HP. Bukan aplikasi resmi.

- Beranda, pencarian judul dan cerita, filter tema, dan filter bahasa suara
- Pemutar layar penuh dengan daftar episode, subtitle, komentar, dan lanjut otomatis
- Daftar simpanan dan riwayat tontonan
- Tema gelap dan terang, bisa ikut pengaturan HP
- Bahasa aplikasi ikut bahasa HP: 24 bahasa, selebihnya memakai bahasa Inggris

**[Unduh APK terbaru](https://github.com/akhfhid/pinedrama-wrapper/releases/latest)** ·
**[Gabung channel Telegram](https://t.me/fourversecv)** untuk kabar terbaru

TikTok mewajibkan login untuk menonton. Kalau aplikasi TikTok terpasang di HP yang
sama, pilih **Masuk lewat aplikasi TikTok** lalu setujui di sana. Selama menunggu,
PineDrama mengecil di pojok layar dan membesar lagi sendiri setelah disetujui. Cara ini
juga untuk akun yang dibuat dengan Google. Selain itu bisa memakai nomor HP atau email.
Login Google langsung tidak tersedia karena Google menolaknya di dalam WebView.

Mengunduh episode tidak tersedia karena hampir semua pembuat drama mematikannya.

## Tampilan v0.5.1

Gambar di bawah adalah rancangannya; isi dan sedikit detail di aplikasi bisa berbeda.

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
- `MainActivity.kt`: WebView, tombol kembali, layar error, login lewat aplikasi TikTok
- `AppText.kt`, `assets/i18n.json`: pilihan bahasa dan semua teks aplikasi
- `CurtainView.kt`: animasi pembuka
- `assets/ui.js`, `ui.css`: Beranda, Cari, Detail, Daftarku, Akun, dan kontrol pemutar
- `assets/drama.js`, `drama.css`: penyesuaian halaman TikTok di bawahnya. Kalau TikTok mengubah halamannya, perbaiki di sini
- `assets/codec.js`: memaksa H.264 agar video tidak membeku (dari tiktok-pc-wrapper)

Terjemahan selain Indonesia dan Inggris belum diperiksa penutur aslinya; koreksi untuk
`i18n.json` diterima.
