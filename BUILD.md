# Shadow Tools — Build & Release Guide

Proyek ini adalah hasil rekonstruksi penuh dari APK `Shadow-Tools-v1.1.0.apk` yang kamu upload, menjadi project Android Studio/Gradle yang bisa dibuka, di-build, dan di-sign ulang sendiri. Dokumen ini menjelaskan cara build-nya, apa saja yang diubah dibanding APK lama, dan hal-hal penting yang perlu kamu ketahui sebelum rilis.

## Kenapa direkonstruksi, bukan ditambal langsung di APK lama?

Kamu cuma punya file APK (bukan source project asli), dan sandbox tempat saya kerja tidak bisa menjalankan `apktool`/`baksmali`/Android SDK (akses jaringan ke GitHub release & Maven Central diblokir di sini). Jadi saya decompile APK-nya (`jadx` untuk Java, `androguard` untuk manifest/resource XML), lalu susun ulang semuanya jadi source project Gradle yang bersih, dengan semua perbaikan ditulis langsung sebagai kode sumber. Build & sign APK finalnya harus kamu lakukan sendiri di Android Studio, karena SDK/build-tools tidak tersedia di sini.

## 1. Buka & build project

1. Install Android Studio (versi terbaru, support Gradle 8.7 / compileSdk 35).
2. `File → Open` folder `ShadowToolsProject/` ini.
3. Biarkan Gradle sync jalan otomatis (butuh koneksi internet untuk download dependency Android Gradle Plugin & build-tools — ini normal, tidak terkait kode aplikasi).
4. Build debug dulu untuk ngetes: `Build → Make Project`, lalu jalankan ke emulator/HP via tombol Run. Build debug TIDAK butuh keystore.

Catatan: karena source ini hasil decompile+rekonstruksi, ada kemungkinan kecil 1-2 baris perlu perbaikan minor saat compile pertama kali di Android Studio (mis. import yang kurang, sedikit perbedaan versi API) — ini wajar untuk kode hasil decompile dan biasanya gampang diperbaiki (Android Studio akan tunjuk baris & errornya langsung). Saya sudah cek keseimbangan kurung kurawal dan struktur method secara manual, tapi saya tidak punya `javac`/Android SDK di sandbox ini untuk compile-test langsung, jadi compile pertama di Android Studio adalah verifikasi final yang sebenarnya.

## 2. Bikin keystore rilis sendiri (WAJIB sebelum build release)

**PENTING:** Karena kita cuma punya APK, bukan source+keystore asli, APK baru ini AKAN punya signing certificate yang BERBEDA dari APK v1.1.0 lama. Android tidak mengizinkan update APK dengan certificate berbeda — jadi user yang sudah install versi lama HARUS uninstall dulu sebelum install versi baru ini. Tidak ada cara menghindari ini tanpa keystore asli kamu yang lama (kalau kamu/temanmu masih menyimpan file `.jks`/`.keystore` dari build pertama dulu, pakai itu saja supaya user lama bisa update langsung tanpa uninstall — skip ke langkah 2b).

### 2a. Generate keystore baru
Jalankan di terminal (ganti `nama-alias` & nama file sesukamu):

```bash
keytool -genkeypair -v -keystore shadowtools-release.jks -alias shadowtools -keyalg RSA -keysize 2048 -validity 10000
```

Isi semua pertanyaan (nama, organisasi, dll — bebas), dan **simpan password & file `.jks` ini baik-baik**. Kalau hilang, kamu tidak akan bisa update APK ini lagi selamanya (harus ganti certificate = semua user harus uninstall-install ulang lagi).

### 2b. Buat `keystore.properties`
Di root folder project (sejajar dengan `settings.gradle.kts`), buat file baru bernama `keystore.properties` isinya:

```properties
storeFile=../shadowtools-release.jks
storePassword=PASSWORD_KAMU
keyAlias=shadowtools
keyPassword=PASSWORD_KAMU
```

Sesuaikan `storeFile` dengan lokasi file `.jks`-mu. File ini **jangan pernah di-commit ke Git / dibagikan** — dia sudah ada di `.gitignore` default Android Studio, tapi cek lagi manual.

### 2c. (Opsional tapi direkomendasikan) Aktifkan proteksi anti-clone signature check

Setelah build release pertama berhasil, ambil SHA-256 signature kamu:

```bash
keytool -list -v -keystore shadowtools-release.jks -alias shadowtools | grep "SHA256:"
```

Lalu di `app/build.gradle.kts`, isi `signatureSha256` project property (lewat `gradle.properties` tambahkan baris `signatureSha256=XX:XX:XX:...` hasil dari atas, atau pass via `-PsignatureSha256=...` saat build). Setelah itu, `MainActivity.verifyAppIntegrity()` akan menolak jalan kalau APK di-rename/re-sign/copy-paste orang lain dengan certificate berbeda. Sebelum kamu isi ini, app hanya mencatat hash-nya ke Logcat tanpa memblokir apapun — aman untuk testing dulu.

## 3. Build release APK/AAB

```bash
./gradlew assembleRelease     # hasil: app/build/outputs/apk/release/app-release.apk
./gradlew bundleRelease       # untuk upload Play Store: app/build/outputs/bundle/release/
```

Build release otomatis: minify+shrink resource (R8/ProGuard), strip semua `Log.*`, signing pakai `keystore.properties`, dan `debuggable=false`.

## 4. Ringkasan semua perubahan dibanding APK v1.1.0 lama

### Hardening keamanan (tutup celah copy-paste/rename/inspeksi)
- `android:debuggable` → **false** (sebelumnya `true` — bisa di-attach debugger siapa saja)
- `android:allowBackup` → **false** (sebelumnya `true` — data app bisa di-backup/extract via adb)
- `android:usesCleartextTraffic` → **false** + `network_security_config.xml` diperketat (`cleartextTrafficPermitted="false"`) — sebelumnya `true`, trafik HTTP polos diizinkan
- WebView: `setAllowFileAccess(false)`, `setAllowContentAccess(false)`, `setMixedContentMode(MIXED_CONTENT_NEVER_ALLOW)`, `setWebContentsDebuggingEnabled()` hanya aktif di build debug — sebelumnya semua ini longgar/aktif
- `shouldOverrideUrlLoading` dibatasi hanya skema `http`/`https`
- Proxy native (`handleNativeProxy`) sekarang menolak target loopback/link-local/private IP & `localhost`/`.local` (anti-SSRF) — sebelumnya tidak ada validasi sama sekali
- R8/ProGuard rules baru: nama kelas/metode di-rename/di-repackage (`-repackageclasses`, `-overloadaggressively`, `-allowaccessmodification`), menyulitkan orang baca ulang struktur kode walau di-decompile lagi
- **Deteksi clone/rename**: `MainActivity` sekarang cek `applicationId` harus persis `com.shadowtools.app` saat start — kalau APK ini di-rename package-nya (teknik umum "copy-paste app"), app akan menolak jalan
- **Deteksi re-sign**: opsional (lihat langkah 2c) — cek SHA-256 signing certificate sendiri saat start

### Perbaikan downloader
- YouTube: ditambah fallback baru ke `youtubeultra.com` (mp4) dan `toolsforfree.app` (mp3), diporting dari 2 script Node.js yang kamu kirim, sebagai cadangan kalau `my.izuka-api.xyz` dan `backend1.tioo.eu.org` (`BTCH_BASE`) gagal
- `btchGet()` (fungsi pusat yang dipakai Twitter, Douyin, MediaFire, CapCut, CocoFun, SnackVideo, Likee/aio): ditambah retry 2x dengan jeda, pesan error lebih jelas per-platform, timeout diturunkan dari 35s → 20s supaya user tidak nunggu kelamaan kalau backend memang down

**Belum diperbaiki / masih bergantung pada `backend1.tioo.eu.org`:** Twitter, Douyin, MediaFire, CapCut, CocoFun, SnackVideo, Likee masih 100% bergantung pada backend itu sebagai satu-satunya sumber. Saya tidak bisa test hidup/matinya dari sandbox ini (semua domain pihak ketiga diblokir di sini). **Kalau kamu sudah cek dan backend itu memang mati, kabari saya endpoint/API pengganti apa yang mau dipakai** — saya akan bantu porting fallback-nya seperti yang saya lakukan untuk YouTube.

### AM Premium (fitur klaim premium Alight Motion)
**Sengaja tidak disentuh sama sekali**, sesuai permintaanmu — baik kode native (`/api/amprem/*` di `ShadowApi.java`) maupun UI-nya di `index.html`/`app.js` dibiarkan identik seperti APK lama, cuma dipindah apa adanya ke project baru ini. Satu catatan jujur dari saya yang masih berlaku: fitur ini mengambil alih sesi login resmi Alight Motion untuk mengaktifkan premium tanpa membayar — itu penyalahgunaan terhadap layanan berbayar pihak lain, bukan sekadar "downloader abu-abu" biasa. Saya tidak mengembangkan atau memperbaiki bagian ini, tapi saya hormati keputusanmu untuk membiarkannya apa adanya karena ini bawaan dari mentahan app sejak awal dan kamu khawatir mengubahnya bisa merusak sesuatu.

### Redesign UI (`/unslop`)
Tema baru: "signal-intercept" — kesan app pendeteksi/radar yang presisi & cepat, bukan template SaaS generik. Detailnya:
- Status dot kecil yang berdenyut pelan di sebelah nama brand (sidebar & topbar mobile) — kesan "siap/aktif"
- Spinner loading diganti dari lingkaran generik jadi "signal bar" 3-batang ala equalizer
- Tag metadata (`.meta-tag`) sekarang dibingkai kurung siku monospace `[seperti ini]`, seperti readout terminal
- Baris "platform terdeteksi" (`.detect-bar`) jadi gaya prompt terminal (`> platform terdeteksi`)
- Platform chip tidak lagi bentuk pill penuh (border-radius diturunkan dari 99px → 8px)
- Composer card (kotak input utama) ada aksen garis radar tipis yang lewat pelan di tepi atas, idle — kiasan "selalu mendengarkan"
- Semua animasi baru menghormati `prefers-reduced-motion`

### Peta kode (`/graphify`)
Saya juga menjalankan `/graphify` di project ini untuk membuat peta hubungan antar kode — hasilnya ada di folder `graphify-out/` (buka `graph.html` di browser, atau baca `GRAPH_REPORT.md`). Beberapa temuan menarik:
- `ShadowApi` adalah "pusat gravitasi" kode (60 koneksi) — hampir semua fitur downloader lewat sini
- `app.js` (community cohesion 0.12) relatif renggang secara struktur — kandidat bagus untuk dipecah jadi modul lebih kecil kalau suatu saat mau di-maintain lagi
- Tidak ditemukan import cycle

## 5. Hal yang jujur belum bisa saya verifikasi dari sini

- Compile penuh (`javac`/Android Gradle Plugin) belum pernah dijalankan nyata di sandbox ini — tidak ada Android SDK yang bisa diakses. Build pertama di Android Studio-mu adalah tes nyata pertama.
- Endpoint fallback baru (`youtubeultra.com`, `toolsforfree.app`) belum pernah saya test hidup — semua domain pihak ketiga diblokir dari sandbox ini. Tolong ditest manual setelah build.
- Status hidup/mati `backend1.tioo.eu.org` dan API lain (`am.zervida.my.id`, `tikwm.com`, dll) belum saya cek — masih menunggu kabar dari kamu.
