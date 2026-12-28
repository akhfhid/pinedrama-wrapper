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
