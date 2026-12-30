# Sekat · Keputusan teknis

[PRD.md](PRD.md) tetap menjadi acuan produk. **Ditetapkan** berarti keputusan berlaku untuk perencanaan. **Kandidat** memerlukan validasi. **Terbuka** berarti keputusan belum diambil. Bukti implementasi dan hasil pengujian dicatat di [PROGRESS.md](PROGRESS.md).

## D01 · Lingkungan pengembangan

**Ditetapkan · 16 Desember 2026 · Semua fase**

Pertahankan [Sekat Android](.github/workflows/android.yml) sebagai workflow debug. Runner GitHub menyediakan Gradle langsung. Semua kompilasi, resolusi dependensi Android, lint dan tes otomatis hanya di GitHub Actions. Pemeriksaan teks dan Git dapat dilakukan di laptop. HP dipakai untuk uji manual APK dari SHA yang sesuai.

Gunakan `sekat_github` untuk membaca Actions dan PR. Pada PR, catat SHA sumber dan SHA merge yang benar-benar dibangun jika berbeda, sesuai [semantik event GitHub](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request). Hasil run lama tidak membuktikan commit baru. Pertahankan satu APK universal di `app/build/outputs/apk/debug/app-debug.apk`.

## D02 · Versi untuk eksperimen

**Versi percobaan pertama · 16 Desember 2026 · 0A · Toolchain digantikan oleh D09**

| Komponen | Acuan dan alasan |
|---|---|
| Toolchain | Pertahankan AGP 8.11.1, Gradle 8.13, JDK 17, compileSdk 36 dan Build Tools 35.0.0 sesuai [matriks AGP 8.11](https://developer.android.com/build/releases/agp-8-11-0-release-notes). Selaraskan perubahan dengan workflow dalam commit yang sama. |
| Android | minSdk 29 dan targetSdk 36 untuk eksperimen. Android 10 tetap usulan minimum produk. |
| Kotlin dan Compose Compiler | 2.2.21 untuk keduanya. Rentang [dukungan Kotlin](https://kotlinlang.org/docs/gradle-configure-project.html) mencakup toolchain ini. [Plugin Compose](https://developer.android.com/develop/ui/compose/compiler) mengikuti Kotlin. |
| UI | Compose BOM 2025.10.01, Activity Compose 1.10.1, Material Icons Core 1.7.8 dan Lifecycle 2.9.4. Lihat [pemetaan BOM](https://developer.android.com/develop/ui/compose/bom/bom-mapping). |
| Avatar | `io.coil-kt.coil3:coil-compose:3.3.0` memakai Kotlin 2.2.0 dan AGP 8.11.1 di [konfigurasi upstream](https://github.com/coil-kt/coil/blob/3.3.0/gradle/libs.versions.toml). |
| Metadata | [Room 2.8.4](https://developer.android.com/jetpack/androidx/releases/room#2.8.4) dengan [KSP 2.2.21-2.0.4](https://github.com/google/ksp/releases/tag/2.2.21-2.0.4) untuk identitas dan antrean penghapusan sejak fase 0. |
| Engine | [GeckoView 162.0.20261204170453](https://mvnrepository.com/artifact/org.mozilla.geckoview/geckoview/162.0.20261204170453) dari repositori Mozilla untuk eksperimen. Pembanding [AndroidX WebKit](https://developer.android.com/jetpack/androidx/releases/webkit) masih direncanakan. |

Penguncian versi ada di [root](build.gradle.kts) dan [modul app](app/build.gradle.kts). Context7 belum tersedia. Deklarasi API diperiksa melalui sumber publik termasuk [GeckoSession rilis 162](https://github.com/mozilla-firefox/firefox/blob/FIREFOX_162_0_RELEASE/mobile/android/geckoview/src/main/java/org/mozilla/geckoview/GeckoSession.java). Resolusi transitif dan build belum diuji. Tinjau pembaruan keamanan termasuk [MFSA 2026-142](https://www.mozilla.org/en-US/security/advisories/mfsa2026-142/) sebelum mengandalkan engine untuk data nyata. Cakupan patch itu pada artefak Android ini belum terverifikasi.

## D03 · Pemisahan profil dan pemilihan engine

**Ditetapkan untuk eksperimen · Pilihan akhir terbuka · 16 Desember 2026 · 0B–0E**

Gunakan satu pemilik runtime per proses. Turunkan konteks persisten dari UUID profil sebelum navigasi pertama. Setiap tab dan popup memiliki profil pemilik. Batalkan popup yang asalnya tidak diketahui. Uji [GeckoView contextId](https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/GeckoSessionSettings.Builder.html) terlebih dahulu. Cocokkan dokumentasi pengembangan Mozilla dengan rilis yang dipatok.

Untuk WebView, cek `MULTI_PROFILE` lalu panggil [setProfile](https://developer.android.com/reference/androidx/webkit/WebViewCompat) segera setelah konstruksi, sebelum konfigurasi lain. Bila tidak tersedia, tandai tidak didukung. Jangan gunakan profil default bersama.

Pilih engine berdasarkan matriks PRD bagian 2. Isolasi data situs tidak mengubah identitas perangkat atau IP. Hormati [kebijakan Google OAuth](https://developers.google.com/identity/protocols/oauth2/policies). Jangan menyalin cookie dari browser eksternal. Periksa izin per profil dan origin serta izin OS saat digunakan. Tolak kesalahan TLS.

## D04 · Penghapusan yang dapat dipulihkan

**Kebijakan ditetapkan · Bukti penyelesaian terbuka · 16 Desember 2026 · 0D**

Setelah konfirmasi, simpan status penghapusan tertunda secara persisten dan blokir akses. Batalkan callback, buang frame dan tutup semua sesi konteks. Bersihkan hanya konteks sasaran dan data lokal terkait. Hapus metadata setelah berhasil. Jika gagal atau belum dapat dikonfirmasi, pertahankan blokir dan coba ulang secara aman setelah restart. Jangan memakai ulang UUID atau membersihkan semua profil.

Pada [sumber GeckoView rilis Firefox 162](https://github.com/mozilla-firefox/firefox/blob/FIREFOX_162_0_RELEASE/mobile/android/geckoview/src/main/java/org/mozilla/geckoview/StorageController.java#L139-L154), `clearDataForSessionContext` mengirim permintaan dan mengembalikan `void`. [ProfileStore.deleteProfile](https://developer.android.com/reference/androidx/webkit/ProfileStore) juga dapat menyelesaikan sebagian pekerjaan disk secara asinkron.

Catat terpisah bukti permintaan, bukti pembersihan konteks lama, dan hasil uji A baru serta B. UUID baru dapat menyembunyikan data lama yang masih tersimpan. Jika API rilis terpilih tidak cukup untuk membuktikan pembersihan, laporkan keterbatasannya sebelum memilih engine.

## D05 · Kepemilikan sesi dan data

**Ditetapkan · 16 Desember 2026 · Fase 0–2**

Satu Activity, Compose Navigation, ViewModel dan StateFlow menangani UI. BrowserEngine mengelola operasi browser. SessionManager mengatur kapasitas terpisah dari siklus hidup kartu Compose. AndroidX Room menyimpan metadata Profile, Group, Tab dan MonitorEntry. DataStore menyimpan preferensi. Fitur Rooms berada di luar cakupan produk.

Mulai dengan tiga halaman hidup termasuk tab sementara. Prioritaskan fullscreen, pin, preview terlihat, lalu sesi terakhir digunakan. Lepas standby setelah sekitar 180 detik atau lebih awal bila RAM menipis. Pisahkan kunci, keanggotaan Monitor dan status sesi.

Periksa `profileId`, `tabId`, generasi, waktu dan hak akses saat memublikasikan frame. Tampilkan Live selama render aktif. Jika berhenti, gunakan Snapshot bertanda waktu atau placeholder. Cache thumbnail hanya di RAM dengan batas awal 24 MiB. Buang saat dikunci, logout terdeteksi atau data dihapus. Jangan menebak progres dari DOM.

## D06 · Identitas visual

**Ditetapkan · 16 Desember 2026 · Semua fase**

Mockup memandu tata letak dan interaksi. Ikuti PRD bagian 8–9 untuk identitas terbaru. Pertahankan `icon`, `roundIcon`, glyph kucing dan jendela, wordmark serta sepuluh WebP. Gunakan [SekatLogo](app/src/main/java/id/sekat/app/ui/SekatLogo.kt) untuk aplikasi dan [ProfileAvatar](app/src/main/java/id/sekat/app/ui/ProfileAvatar.kt) di semua tampilan profil. Simpan `CatAvatar.key` hanya saat pengguna menyimpan draf. Mengedit nama atau avatar mempertahankan UUID dan konteks.

## D07 · Batas prototipe pertama

**Ditetapkan untuk uji CI · 16 Desember 2026 · Fase 0**

- Dua slot Room menyimpan nama, key avatar dan UUID. Tab utama menggunakan UUID sebagai konteks persisten. Popup baru memakai konteks pembuka. GeckoView mengelola penyimpanan situs. Setelah proses mati, buka kembali beranda pada konteks yang sama tanpa menyalin cookie, riwayat, URL atau formulir ke Room.
- Dua keadaan UI Compose dan BackHandler cukup untuk percobaan ini. Navigasi Compose antarlayar produk, grup, Monitor dan preferensi DataStore mengikuti fase selanjutnya. Peralihan preview ke fullscreen memakai sesi yang sama dan mengganti view secara instan agar frame lintas profil tidak ikut transisi.
- Preview memakai frame dari `capturePixels()` dengan lapisan piksel hanya-baca. Interval percobaan 900 ms pada preview dan 2.200 ms saat fullscreen untuk Snapshot. Batasi satu permintaan berjalan per view dan periksa tiket serta dokumen saat hasil tiba. Validasi Live, RAM, perubahan ukuran dan dampak FLAG_SECURE di HP.
- Unggahan memakai pemilih dokumen sistem. Salinan sementara di cache privat dipisah per UUID dan dibersihkan saat membuka aplikasi serta saat penghapusan. Unduhan memerlukan pemilihan tujuan oleh pengguna. Hanya permintaan lokasi origin aktif yang dapat meminta izin OS.
- Sesudah permintaan penghapusan terkirim, pengguna dapat membuat profil baru di slot yang sama. UUID lama tetap tercatat sebagai tertunda dan dicoba ulang ketika aplikasi dibuka. Ketiadaan sinyal selesai di D04 tetap menjadi penghambat keputusan akhir.

## D08 · Validitas sesi dan bukti CI

**Ditetapkan untuk eksperimen · 17 Desember 2026 · 0A–0E**

- Pertahankan versi D02 dan satu Activity peluncur dengan [singleTask](https://developer.android.com/guide/topics/manifest/activity-element#lmode). Hindari dua pemilik sesi yang dapat bersaing saat menghapus profil. Browser tetap mengabaikan payload intent luar.
- Terapkan HTTPS-only juga pada [runtime GeckoView](https://github.com/mozilla-firefox/firefox/blob/FIREFOX_162_0_RELEASE/mobile/android/geckoview/src/main/java/org/mozilla/geckoview/GeckoRuntimeSettings.java). Nonaktifkan debug logging Gecko, keluaran konsol dan remote debugging. Periksa log engine di HP sebelum menggunakan data nyata.
- Berikan izin satu kali untuk popup dari gestur pada origin aktif. Batalkan ketika dokumen atau profil berubah. Pertahankan pembuka selama tab anak ada pada kondisi RAM normal. Saat penuh, minta pengguna memilih tab. Lihat [SessionManager](app/src/main/java/id/sekat/app/browser/SessionManager.kt).
- Status Live memerlukan frame tab utama pada generasi aktif, sinyal render dan usia kurang dari tiga detik menurut jam monoton. Waktu kalender hanya untuk menampilkan waktu Snapshot. Perubahan status render membatalkan capture yang masih berjalan tanpa membatalkan pemilih berkas untuk dokumen yang sama.
- Batalkan transfer profil terkait dan tunggu pekerjaan I/O berhenti sebelum membersihkan cache unggahannya. Pertahankan antrean D04. Form pengganti dapat memakai nama dan avatar lama, tetapi seluruh sesi dimulai dari UUID baru.
- Catat SHA sumber, SHA checkout dan hash APK di [workflow](.github/workflows/android.yml). Periksa hasil JUnit secara eksplisit agar job gagal bila suite hilang, kurang dari 16 tes, ada tes dilewati, atau ada kegagalan. Periksa [matriks HP](PHASE0.md) terpisah.

## D09 · Toolchain untuk GeckoView 162

**Disetujui · 17 Desember 2026 · 0A**

[Run pertama](https://github.com/pandjiSTR/sekat/actions/runs/49973488485) gagal pada metadata AAR. GeckoView 162 memerlukan compileSdk 37. Core dan Core KTX 1.19.1 serta Lifecycle Runtime Compose 2.11.0 yang terpilih secara transitif juga memerlukan AGP minimal 9.1. Versi pada D02 adalah deklarasi langsung, bukan jaminan versi transitif.

Pertahankan engine, JDK 17, minSdk 29 dan targetSdk 36. Gunakan [AGP 9.2.1, Gradle 9.4.1 dan Build Tools 36.0.0](https://developer.android.com/build/releases/agp-9-2-0-release-notes) bersama compileSdk 37. Pakai [Kotlin bawaan AGP](https://developer.android.com/build/migrate-to-built-in-kotlin) dengan [KGP](https://kotlinlang.org/docs/gradle-configure-project.html) dan Compose Compiler 2.4.21, serta [KSP 2.3.15](https://github.com/google/ksp/releases/tag/2.3.15). Validasi melalui CI pada SHA baru.

## D10 · SDK minor 37.2 menggantikan D09

**17 Desember 2026 · 0A** — [Run 49974584162](https://github.com/pandjiSTR/sekat/actions/runs/49974584162) dengan AGP 9.2.1 memperlihatkan syarat minor GeckoView 162 yang tidak terlihat pada AGP 8.11.1. Gunakan [SDK 37.2](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp), [AGP minimal 9.4.0](https://developer.android.com/build/releases/about-agp), [Gradle 9.6.0](https://developer.android.com/build/releases/agp-9-4-0-release-notes), [Kotlin dan Compose Compiler 2.5.0](https://kotlinlang.org/docs/gradle-configure-project.html) dan [KSP 2.3.16](https://github.com/google/ksp/releases/tag/2.3.16) untuk perbaikan dependensi task Kotlin bawaan. JDK, Build Tools, minSdk, targetSdk dan GeckoView tetap.

## D11 · Android System WebView untuk fase 0

27 Desember 2026. Pengguna memilih WebView sistem untuk mengurangi ukuran APK. Gunakan [AndroidX WebKit 1.18.0](https://developer.android.com/jetpack/androidx/releases/webkit) dan pertahankan toolchain D10. Distribusikan satu APK tanpa runtime GeckoView. Perangkat tanpa MULTI_PROFILE tidak dapat membuka profil. Setiap tab memakai [setProfile](https://developer.android.com/reference/androidx/webkit/WebViewCompat) dengan UUID yang diverifikasi sebelum pengaturan dan navigasi.

Basis data baru hanya mengimpor UUID, nama, slot dan avatar profil aktif pada pembaruan di tempat. Data situs dan jurnal GeckoView tetap terpisah. Pengguna login ulang. Blokir profil sebelum menutup tab dan menghapus lewat [ProfileStore](https://developer.android.com/reference/androidx/webkit/ProfileStore). Izinkan pengganti ber-UUID baru setelah nama lama tidak terdaftar. Coba ulang saat startup jika terkunci. Penghapusan disk asinkron perlu diuji terpisah.

[WebChromeClient](https://developer.android.com/reference/android/webkit/WebChromeClient) tidak menjamin identitas frame peminta popup. Tolak popup dan tawarkan tab independen setelah konfirmasi hanya untuk ketukan tautan HTTPS teridentifikasi. Alur yang membutuhkan window.opener mungkin gagal. Uji login resmi yang tersedia pada HP.

## D12 · Uji instrumentasi pada emulator GitHub

27 Desember 2026. Pisahkan workflow emulator dari build debug. Gunakan AVD API 36 sekali pakai dengan KVM di runner GitHub. Jalankan tiga metode instrumentasi pada satu instalasi dengan penghentian proses di antaranya. Setiap pemanggilan harus melaporkan satu tes lulus. Gunakan origin HTTPS sintetis yang sama lewat navigasi WebView dan respons lokal dari shouldInterceptRequest di APK tes, tanpa akun atau lalu lintas ke situs nyata. Bukti hanya berupa hasil per tahap, identitas build dan penyedia WebView, gambar beranda awal serta frame uji. Pertahankan FLAG_SECURE. Tes ini tidak membuktikan login, transport TLS, penghapusan fisik disk atau perilaku HP.

## D13 · Isolasi service worker dan izin lokasi

Gunakan dua skrip berbeda pada origin dan scope yang sama di WebView emulator. Periksa daftar registrasi dan identitas pekerja aktif dengan MessageChannel. Izin Android berlaku untuk seluruh aplikasi. Persetujuan situs diperiksa per dokumen aktif dan tidak disimpan. Uji dua arah dengan GPS emulator lalu cabut izin Android dan periksa penolakan. Jangan catat koordinat atau beri izin lokasi presisi.

## D14 · Fase 1 dan metadata profil

28 Desember 2026. Pengguna meminta kelanjutan setelah uji isolasi emulator. Pertahankan status eksperimen sampai matriks HP selesai. Room versi 2 menambah grup, beranda dan pin. Migrasi mempertahankan UUID serta jurnal hapus. Grup bawaan menjadi penanda inisialisasi agar menghapus profil terakhir tidak memunculkan kembali dua profil lama. Hapus data dahulu sebelum menghapus metadata atau membuat pengganti. Batasi 50 profil dan terapkan validasi satu batch sebelum transaksi. DataStore menyimpan mode daftar atau kisi. Layar Monitor dan kunci biometrik mengikuti tahap tersendiri.

## D15 · Monitor dan proteksi

28 Desember 2026. Room versi 3 mempertahankan ID lama dan mencatat keanggotaan Monitor dengan foreign key. Proteksi profil disimpan terpisah dari status autentikasi sementara. Kunci aplikasi menggunakan DataStore. Android menangani biometrik atau kredensial layar. Frame tidak disimpan ke disk. Sesudah jeda, penguncian atau pelepasan tiket lama tidak lagi berlaku. Halaman tanpa frame baru tidak dihitung Live.

## D16 · Pengukuran dan beta

Atas permintaan pengguna, implementasikan fase 2–3 sebelum memicu pengujian. Pisahkan varian benchmark dari debug dan release biasa. Gunakan AVD khusus tanpa jaringan dan data pengguna. Hanya varian ukur memiliki batas lima halaman. Tidak ada signing produksi, publikasi atau perubahan visibilitas. Bukti HP tetap dibutuhkan untuk evaluasi publik. Lihat [BETA.md](BETA.md).

## D17 · Dashboard, transisi dan pengukuran

28 Desember 2026. Atas permintaan pengguna hilangkan merek di kiri atas dari Profil dan Monitor. Pertahankan ikon launcher dan identitas di tengah layar kunci. Baca Room, preferensi dan kemampuan WebView secara paralel sebelum interaksi. Gunakan R8 untuk release dan varian startup yang ditandatangani sementara di CI. Bandingkan instalasi biasa dengan Baseline Profile terpasang menggunakan commit frame pertama yang berisi data. Jalankan pengukuran interaksi pada benchmark tanpa minifikasi agar tes bisa mengakses model langsung. Ukur expand dan fullscreen melalui jam Android dengan animasi skala 1. Profil ART tidak mengubah konteks WebView.

## D18 · Akses dashboard dan dukungan profil

28 Desember 2026. Hasil 9280357 memperlihatkan biaya startup masih tinggi. Revisi D17 agar dashboard dapat digunakan setelah data dan status kunci siap. Periksa kemampuan WebView setelah frame tersebut atau saat permintaan buka pertama. Periksa dahulu jika ada jurnal penghapusan. Tunggu jawaban sebelum membuka halaman, tawarkan pembatalan dan batalkan saat aplikasi terkunci. Tetap tolak pembukaan bila MULTI_PROFILE tidak tersedia. Gunakan frame tersimpan ketika membuka kartu yang sudah memiliki pratinjau.

## D19 · Beban grafis AVD

28 Desember 2026. Jalankan SwiftShader dan ANGLE SwiftShader pada resolusi yang sama, periksa renderer aktual dan ukur beban GPU. Catat waktu startup instalasi biasa dan ART secara terpisah. Kegagalan lima halaman pada f87869a menunjukkan risiko capture serentak. Atur jeda awal berdasarkan tiket, perkecil frame kartu mini dan pertahankan kriteria kesegaran serta jumlah anggota yang diuji. Kapasitas normal tiga halaman.

## D20 · Jadwal capture Android

28 Desember 2026. Pada 0d984e3 umur frame melebihi tiga detik untuk beban lima halaman pada kedua renderer. Pisahkan waktu capture dari jam animasi Compose. Gunakan lifecycleScope pemilik layar, aktif saat STARTED dan batalkan saat host atau tiket dilepas. Laporkan usia tertua antarhalaman saat akhir interval uji. Waktu kedaluwarsa, kelengkapan frame, pemeriksaan tiket dan ambang tiga detik tetap sama.

## D21 · Jalur awal dan pengujian restart

28 Desember 2026. Pisahkan [aturan tata letak DEX](https://developer.android.com/topic/performance/startupprofiles/dex-layout-optimizations) untuk pemuatan data dan dashboard dari Baseline Profile yang juga mencakup perpindahan profil. Gunakan aturan manual sebagai titik awal. Pada probe restart beri batas tiga permintaan identitas enam detik per permintaan ke worker aktif yang sama. Tidak ada pendaftaran ulang atau pengabaian respons salah.

## D22 · Penyimpanan proses dan pembanding grafis

28 Desember 2026. Buka penyimpanan preferensi dan siapkan koneksi Room yang sudah ada saat proses aplikasi mulai. Hanya model layar yang memeriksa ulang data aktual, status kunci dan jurnal penghapusan sebelum interaksi. Tidak ada WebView atau autentikasi dalam Application. Pertahankan resolusi, skala animasi, jumlah sampel dan pengukuran dari awal proses hingga commit dashboard. Setelah pengujian transisi, ukur animasi satu View dalam jendela yang sama untuk membedakan beban renderer emulator dari beban aplikasi. Angka pembanding dilaporkan terpisah.

## D23 · Animasi dan pemeriksaan pra-beta

28 Desember 2026. Uji gambar sementara fullscreen dengan properti ImageView. Batalkan saat pemilik berubah, kosongkan drawable saat dilepas dan pertahankan gerak instan untuk preferensi pengurangan gerak. Baca metadata awal sekali dari koneksi Room bersama, tetap verifikasi kunci terkini sebelum menampilkan akun. Setelah kontrol ANGLE d768f64 terlambat 64 dari 69 frame, uji dua inti virtual agar renderer software memiliki lebih banyak waktu CPU host. Pertahankan resolusi dan animasi, serta catat pembanding sendiri. Pengujian berikutnya mencakup pembuatan ulang Activity dan teks 200% di AVD.

## D24 · Ekspansi kartu dan waktu awal proses

28 Desember 2026. Gunakan satu nilai animasi 280 ms untuk ketinggian area pratinjau dan rotasi panah. Saat kartu ditutup, lepaskan konten segera dan simpan tinggi terakhir selama animasi. Setelah [pengujian 1ddab81](https://github.com/pandjiSTR/sekat/actions/runs/52330525374), tampilkan rincian satu sampel p95 per instalasi, termasuk waktu sebelum Activity. Pertahankan sepuluh sampel, awal proses, batas waktu PRD dan pembanding grafis. Pisahkan keberhasilan menjalankan tes dari pencapaian target waktu.

## D25 · Pilihan penghapusan dan pemulihan

29 Desember 2026. Room v4 menyimpan pilihan RESET atau DELETE dalam baris pending sebelum menghentikan sesi. Setelah UUID hilang dari WebView, RESET mengganti UUID dalam transaksi dan mempertahankan konfigurasi serta proteksi. DELETE membuang metadata. Kedua tindakan menghapus keanggotaan Monitor. Operasi lama memakai REVIEW untuk mempertahankan keputusan manual. Jangan membuka kembali UUID lama bila proses terputus. Pembersihan disk WebView dapat berlanjut setelah konfirmasi.

## D26 · Validasi lintas fase

29 Desember 2026. Lindungi rantai pembuka tab aktif saat memori menipis. Uji tautan HTTPS yang dikonfirmasi pengguna, pengembalian draf dan penolakan tab keempat. Uji cookie sintetis 50 profil satu per satu, kemudian baca dalam urutan terbalik di proses baru. Uji ini menambah cakupan dua akun pada origin yang sama. Periksa manifest hasil penggabungan pada APK release tanpa menyimpan kunci produksi atau mengunggah APK release.

## D27 · Rilis internal dan privasi frame

29 Desember 2026. Pendeteksian logout menggunakan jalur navigasi yang dikenali atau HTTP 401 dokumen utama. Batalkan capture dan hapus semua frame untuk UUID itu, termasuk tab pembuka. Setiap halaman memerlukan navigasi baru sebelum boleh tertangkap kembali. Tes tidak menebak status login dari isi situs.

Permintaan versi release menghasilkan 0.3.0 dengan kode 6. Pengemasan hanya dipicu manual di main setelah kedua workflow lulus pada SHA yang sama. Kunci permanen tidak dikonfigurasi. APK internal ditandatangani kunci sementara yang dibuat dan dibuang di runner. Sertakan APK dan AAB tanpa tanda tangan untuk pengelola rilis. Jangan memublikasikan versi ini atau menyertakan kunci dalam artifact. Prosedur mengikuti [penandatanganan APK](https://developer.android.com/tools/apksigner).

## D28 · Uji pembaruan dan pemisahan kunci

29 Desember 2026 · Fase 3B · Dipilih untuk 0.3.1. Kunci sementara D27 tidak disimpan. Bangun ulang [0.3.0](https://github.com/pandjiSTR/sekat/commit/1220291cb7d5e39f2d9b20aa34c2fc9627047ff5) dan gunakan satu identitas sementara untuk menguji [pembaruan di tempat](https://developer.android.com/tools/adb) di AVD. Periksa pin kedua profil (Room) dan tampilan kisi (DataStore) tanpa menghapus data di antara kedua versi. Pengujian ini tidak mengukur persistensi login situs.

Gunakan skrip yang sama untuk menguji tanda tangan APK dan AAB sementara dan untuk job opsional dengan kunci tetap. Job kedua menunggu keberhasilan pengujian, memeriksa checksum dari job pertama, memakai [environment terproteksi](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments) dan tidak menjalankan Gradle. Kunci tetap tidak tersedia di sesi ini. Hindari publikasi dan penggunaan kunci tetap sampai hak distribusi dan akses artifact disetujui.

## D29 · Startup dan transisi Fase 3C

29 Desember 2026. Pada bd5397e waktu hingga data siap dan waktu pengiriman frame sama-sama bervariasi tinggi. Baca profil dan keanggotaan Monitor memakai satu kueri Room di IO, pertahankan pemeriksaan DataStore dan jurnal penghapusan. Jendela memakai satu latar opak dari Compose. Gunakan [overlay visual](https://developer.android.com/reference/android/view/ViewGroupOverlay) sementara selama 350 ms dengan pelepasan saat tampilan berubah. Pisahkan waktu CPU proses dan waktu nyata hingga commit frame. Pertahankan sampel pertama, kontrol satu View dan skala animasi.

## D30 · Perbaikan penantian frame dan prarilis unduhan

29 Desember 2026. Pada d4382a9, tes Compose pertama di dua runner macet walaupun peluncuran proses biasa berhasil. Jangan menahan pre-draw sampai efek komposisi selesai. Lepaskan penantian ketika pembacaan data berakhir. Tunggu animasi kartu selesai sebelum memasang ulang renderer jika cuplikan sudah tersedia. Pramuat variasi font melalui resolver Compose.

Pada sampel 3123 ms di ANGLE, CPU proses hanya 231 ms. Untuk menguji pengaruh perebutan CPU dengan rasterisasi software, sisakan satu CPU host bagi eksekusi tamu saat dua thread KVM teridentifikasi. Catat konfigurasi aktual. Pertahankan kontrol dan seluruh waktu mentah. Hasil lintas runner tidak membuktikan penyebab tunggal.

Atas permintaan pengguna, izinkan prarilis APK uji dari workflow manual dengan opsi khusus. Job tanpa checkout memakai izin tulis hanya setelah seluruh validasi release lulus. Periksa SHA, tag dan checksum APK. Tidak ada penandatanganan tetap atau unggahan ke Play Store.

## D31 · Identifikasi CPU tamu pada runner

29 Desember 2026. Kedua benchmark c71aca3 melaporkan nol thread bernama sesuai pola KVM sehingga tetap memakai penjadwalan standar. Kenali dua thread yang benar-benar menjalankan tamu memakai kolom 43 [statistik proses Linux](https://man7.org/linux/man-pages/man5/proc_pid_stat.5.html) di proses emulator milik job atau anak QEMU dari SDK. Bila identifikasi tidak meyakinkan, pertahankan penjadwalan bawaan. Catat jumlah worker yang benar-benar dialihkan. Perubahan ini hanya menguji kontensi di CI dan tidak mengubah APK.

**Tindak lanjut D31** — Hasil 3f24d37 di BETA.md menunjukkan p95 startup biasa lebih rendah pada SwiftShader dan lebih tinggi pada ANGLE. P95 sesi hangat ANGLE juga melewati 350 ms. Batasi percobaan alokasi CPU hanya untuk SwiftShader. Pertahankan angka dari kedua konfigurasi. Perbedaan tidak boleh diklaim sebagai perbaikan APK.

## D32 · 30 Desember 2026 · Fase 3C · Keterbacaan profil

Disetujui untuk implementasi melalui [audit 001](anti-slop/audit-001-2026-12-30.md). Simpan preferensi kisi saat lebar jendela atau skala teks hanya memungkinkan satu kolom. Dua kartu memerlukan masing-masing 160 dp dikalikan skala teks minimal 1, ditambah margin dan jarak 52 dp. Siapkan baris terpisah untuk status sesi dan sematan agar keduanya tidak saling menutupi. Saat Monitor fokus berisi dua profil, keduanya memakai lebar penuh. Batas sesi dan syarat isolasi D11 tetap berlaku.

## Memperbarui catatan

Tambahkan entri bernomor dengan tanggal, tahap, status, alasan, dampak dan tautan bukti. Bila keputusan berubah, tandai entri sebelumnya sebagai digantikan dan tautkan keputusan baru. Pertahankan riwayatnya.
