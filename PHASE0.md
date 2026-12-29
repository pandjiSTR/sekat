# Sekat · Pengujian fase 0

**28 Desember 2026 · Terbaru** — Pada `3c1a217d980e1a9739b53f5b60f331cd8644ef3a` [build](https://github.com/pandjiSTR/sekat/actions/runs/52145071467) dan [sepuluh tahap emulator](https://github.com/pandjiSTR/sekat/actions/runs/52145071436) lulus. [APK debug](https://github.com/pandjiSTR/sekat/actions/runs/52145071467/artifacts/17989629102) 32.097.235 byte. [Laporan dan gambar emulator](https://github.com/pandjiSTR/sekat/actions/runs/52145071436/artifacts/17990901120). Tujuh tahap isolasi dijalankan ulang, disusul migrasi Room 1→2, pembuatan 48 profil tambahan dan pemulihan 50 profil. API 36, Pixel 6 x86_64, RAM 3.072 MiB, Android System WebView 133.0.6943.137. Bukti HP tetap terpisah.

**27 Desember 2026 · Riwayat** — [Sekat Android](https://github.com/pandjiSTR/sekat/actions/runs/52100855374) dan [Sekat Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52100855559) lulus pada `4765258617e61ccf18ec95f2f25b57df16e7feb5`. [APK](https://github.com/pandjiSTR/sekat/actions/runs/52100855374/artifacts/17972766293) dan [laporan Android](https://github.com/pandjiSTR/sekat/actions/runs/52100855374/artifacts/17972721426). Lihat rincian uji emulator di bawah.

**27 Desember 2026 · Build awal Android System WebView** — [CI 52097437254](https://github.com/pandjiSTR/sekat/actions/runs/52097437254) lulus pada `8f61ccd`. Wajib ada `MULTI_PROFILE` pada penyedia WebView. Jika tidak tersedia, perbarui WebView dan buka ulang aplikasi. Uji juga perangkat tanpa dukungan dan pastikan tidak ada situs yang terbuka. Lihat [D11](DECISIONS.md).

**Riwayat GeckoView 17 Desember 2026 — build debug lulus pada [60a167b](https://github.com/pandjiSTR/sekat/commit/60a167b3224ee4754d716484bdbca1bbcfd4028c).** Lihat [D10](DECISIONS.md) untuk toolchain dan [riwayat setiap run](PROGRESS.md). Belum ada keputusan akhir engine. Gunakan akun uji dan berkas sintetis sampai isolasi terverifikasi.

## Build pertama

1. Git lokal memakai `main` dan `origin` mengarah ke [pandjiSTR/sekat](https://github.com/pandjiSTR/sekat). Periksa perubahan dan sertakan `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/build.gradle.kts`, seluruh `app/src/`, [workflow](.github/workflows/android.yml) dan dokumen proyek dalam commit pertama. Sertakan juga `.gitignore`, `.gitattributes`, `.agents/skills/`, `SKILLS.lock.json`, konfigurasi MCP tanpa rahasia dan `mockups/`. Jangan sertakan kunci, log, sesi, APK atau data pengguna.
2. Setelah diotorisasi, push ke `main` atau `master`, atau buka PR. Alternatifnya jalankan **Actions → Sekat Android → Run workflow** setelah workflow tersedia di branch default. Perubahan Markdown saja tidak memicu build.
3. Catat SHA target dan tautan run. Untuk PR, bedakan SHA kepala PR dari SHA merge yang di-checkout. Periksa job `debug` untuk resolusi, kompilasi, `:app:testDebugUnitTest`, `:app:lintDebug` dan `:app:assembleDebug`. Seluruh proses ini hanya di runner GitHub. Periksa jumlah tes di laporan. Status tanpa tes yang dijalankan belum cukup.
4. Ringkasan run mencatat SHA sumber dan checkout. Setelah Gradle berhasil, workflow memeriksa XML JUnit untuk minimal 23 tes yang seluruhnya lulus tanpa dilewati, memeriksa satu APK debug tanpa libxul, libmozglue atau omni.ja dan mencatat SHA-256 berkasnya. Hasil yang diharapkan berupa satu APK universal `app/build/outputs/apk/debug/app-debug.apk` dengan nama artifact `Sekat-debug.apk` dan laporan `Sekat-reports` jika tersedia. Retensi tujuh hari. Bila gagal, catat kegagalan pertama yang relevan dan penyebab yang sudah disamarkan. Verifikasi perbaikan pada SHA baru.
5. Uji manual pada HP memakai APK tepercaya dari run yang dicatat. Uji persistensi pada instalasi yang sama. Menghapus aplikasi menghapus data dan kunci debug bisa berubah antar-run.

| Bukti | Hasil Android System WebView |
|---|---|
| SHA sumber, checkout dan kedua artifact | `8f61ccd0b0782f61ead5cdf191f19a8c18aecacb` |
| Build debug, lint dan 20 tes JVM | Lulus. [Laporan](https://github.com/pandjiSTR/sekat/actions/runs/52097437254/artifacts/17971079317) dan pemeriksaan XML JUnit. |
| [Sekat-debug.apk](https://github.com/pandjiSTR/sekat/actions/runs/52097437254/artifacts/17970963502) | 30.155.645 byte (28,76 MiB), turun 94,83%. Pemeriksaan berkas GeckoView lulus. Kedaluwarsa 3 Januari 2027 pukul 17.52 WIB. |
| SHA-256 metadata artifact GitHub | `f1d0e90be1876f3189b95fc06c1f71854350cb02d49decba598506d111e6fe13` |
| Uji HP dan versi penyedia WebView | Belum tersedia. Empat tes tambahan hanya menguji logika impor identitas dan penghapusan profil. |

| Bukti | Hasil GeckoView terdahulu |
|---|---|
| SHA sumber / SHA dibangun / run hijau | `60a167b3224ee4754d716484bdbca1bbcfd4028c` / sama / [49975373845](https://github.com/pandjiSTR/sekat/actions/runs/49975373845) |
| Resolusi, kompilasi, lint dan APK | Lulus di runner GitHub. [Sekat-debug.apk](https://github.com/pandjiSTR/sekat/actions/runs/49975373845/artifacts/17080591417) berukuran 583.335.995 byte, kedaluwarsa 24 Des 2026 pukul 11.27 WIB. |
| SHA-256 dari metadata artifact APK GitHub | `2d31fcd2bfd1ad5c3145632447576179168b4e24f6bfec221bfdca0b6da7f197` |
| [16 tes logika JVM](app/src/test/java/id/sekat/app/browser/SessionManagerTest.kt) | Lulus, pemeriksaan JUnit berhasil. [Sekat-reports](https://github.com/pandjiSTR/sekat/actions/runs/49975373845/artifacts/17080970829). |
| Perangkat, Android, RAM, versi engine dan tanggal | Belum tersedia |

Tes JVM mencakup pemetaan UUID, penggunaan ulang sesi, pin, kapasitas 1 dan 3, LRU, timeout, tekanan RAM, 50 profil, callback A → B → A, pemblokiran saat capture, UUID pengganti, batas cache, masa berlaku Live, pemilik popup, retensi tab pembuka dan validasi origin. Pengujian ini tidak membuka GeckoView, memeriksa database pada HP atau membuktikan isolasi situs.

## Uji emulator di GitHub Actions

Pada [dcc6674](https://github.com/pandjiSTR/sekat/actions/runs/52142456112) ketujuh tahap isolasi lulus. Service worker A dan B membalas pesan dengan identitas masing-masing pada scope yang sama. Registrasi B bertahan setelah penggantian A. Izin lokasi perkiraan diuji dua arah dengan penyedia uji Android, lalu ditolak setelah pencabutan izin OS. Tidak ada koordinat yang disimpan. Fase 1 menambahkan tiga tahap untuk memigrasi metadata, membuat 48 profil tambahan dan memeriksa 50 profil setelah restart.

[Sekat Emulator](.github/workflows/emulator.yml) dijalankan untuk push kode ke main atau secara manual. [Skrip runner](.github/scripts/emulator.sh) menjalankan [tujuh tahap](app/src/androidTest/java/id/sekat/app/WebViewJourneyTest.kt) berurutan dengan force-stop, tanpa instal ulang atau penghapusan data global. Lihat D12. Periksa SHA dan artifact `Sekat-emulator-API36`.

1. Buka dashboard, tulis dan baca cookie persisten, localStorage, IndexedDB dan Cache Storage pada origin yang sama. Pindah sepuluh kali. Uji frame Live dan ketukan menuju fullscreen tanpa reload. Ganti nama A.
2. Daftarkan service worker A dan B, uji pesan dan isolasi scope. Uji persetujuan lokasi A dan penolakan B, balik keputusan sesudah restart, lalu cabut izin Android dan pastikan dua permintaan ditolak.
3. Buka proses baru, baca kembali kedua profil. Batalkan lalu konfirmasi hapus A saat preview aktif. Pastikan tab dan frame A hilang dan B masih utuh.
4. Setelah restart berikutnya, cek daftar profil WebView, buat ulang A dengan UUID baru, pastikan penyimpanan kosong dan periksa B lagi.

**Riwayat 4765258 sebelum penambahan pengujian lokasi dan service worker** — Tiga tahap di atas lulus pada AVD Pixel 6, Android API 36 x86_64, RAM 3.072 MiB, com.google.android.webview 133.0.6943.137. [Laporan dan dua gambar](https://github.com/pandjiSTR/sekat/actions/runs/52100855559/artifacts/17972647653). Logo dan dua avatar terlihat pada dashboard. Dekode Coil menggunakan bitmap perangkat lunak di proses tes untuk memastikan gambar terbaca oleh Canvas. Preview menampilkan halaman uji. Data lokal dilayani pada origin yang sama lewat intersepsi respons tes. Pengujian tidak menggunakan akun, jaringan Muse.ai atau perangkat fisik. Matriks HP tetap terbuka.

## Cara memakai prototipe

- Ketuk kartu **Profil A** atau **Profil B** untuk membuka Muse.ai. Ketuk domain di toolbar bawah untuk membuka alamat HTTPS pengujian. Domain berasal dari navigasi aktual. Gunakan tombol mundur, maju, muat ulang dan tutup untuk kembali ke daftar.
- Ketuk identitas di toolbar untuk berpindah profil. Menu **Tab** menampilkan sesi yang masih ditahan. Tautan HTTPS yang teridentifikasi dari ketukan dapat dibuka setelah konfirmasi dalam tab independen di profil yang sama. Popup skrip ditolak. Saat penuh, tutup satu tab lalu ulangi tindakan.
- Ketuk panah kartu untuk menampilkan satu preview tab utama. Ketuk preview atau **Layar penuh** untuk mengambil alih sesi. **Lepas sesi** menutup renderer. Snapshot terakhir hanya tersedia bila frame pernah berhasil diambil dan masih tersimpan di RAM.
- Gunakan **Edit profil** untuk menguji nama dan avatar. **Pin sesi** memberi prioritas retensi. **Hapus data profil** membutuhkan konfirmasi.
- Login dilakukan di halaman [Muse.ai](https://muse.ai/) asli. Halaman publik menampilkan metode email atau nomor ponsel saat diperiksa. Gunakan email uji bila tersedia dan catat metode lain secara terpisah. Jika penyedia membatasi login tertanam, catat batas tersebut. Jangan mengakali pembatasan, menyalin cookie atau mengirim kredensial ke pengembang.

## Bukti emulator 29 Desember 2026

[1220291](https://github.com/pandjiSTR/sekat/actions/runs/52467776834) menyelesaikan 22 tahap aplikasi. Logout melalui navigasi di tab anak membuang frame profil yang sama, mempertahankan frame B dan menahan capture hingga navigasi baru. Pemulihan transaksi setelah penghentian proses menghilangkan kedua UUID lama dan membuat satu pengganti sesuai tindakan RESET. DELETE tidak membuat pengganti.

Pada pengukuran terpisah, nama 50 konteks WebView sintetis yang dibuat tanpa memuat halaman tidak ditemukan dalam registri setelah proses segera dihentikan. Tidak ada nama yang dibuat ulang oleh pembaca uji. Data cookie pada nama yang hilang tidak dapat diperiksa. Aplikasi tetap membuat WebView saat pengguna membuka situs. Semua 50 profil yang telah membuka dokumen lolos pemeriksaan empat penyimpanan dan penanda terpisah setelah restart. Ini belum membuktikan dukungan login Muse.ai.

Pada [bc6c7ab](https://github.com/pandjiSTR/sekat/actions/runs/52369577721), 19 skenario berjalan di satu instalasi WebView 133.0.6943.137 API 36. Gestur pada tautan dengan target baru menghasilkan permintaan konfirmasi. Tab anak memakai UUID pembuka. Setelah dua langkah Back, WebView semula dan isi draf masih ada. Uji hapus data A memastikan UUID lama hilang dari registri, UUID baru kosong dan data B tetap ada. Uji hapus kartu terpisah juga memeriksa pembatalan.

Keempat penyimpanan halaman serta penanda cookie pada path terpisah cocok di 50 profil sebelum dan sesudah restart. Pengujian ini membuka dokumen sintetis di setiap profil. Pada [89fce34](https://github.com/pandjiSTR/sekat/actions/runs/52367692333), skenario sebelumnya langsung membuat WebView dan menulis penanda tanpa membuka dokumen di semua profil. Slot 48 gagal saat dibaca setelah restart. Hasilnya belum membedakan penanda hilang dari penanda salah. Kasus tersebut masih terbuka. Belum ada hasil login nyata, penghapusan fisik disk atau pengujian HP.

## Matriks manual per SHA

Salin tabel untuk setiap kombinasi SHA, perangkat dan engine. Rekam model, versi OS, RAM, versi engine, waktu, langkah yang berbeda, hasil dan kendala. Gunakan **lulus**, **gagal**, **belum diuji** atau **tidak didukung**. Simpan hanya hasil komparasi tanpa isi cookie, data akun, token, URL sensitif, percakapan atau screenshot pengguna.

Gunakan satu origin HTTPS uji yang dikuasai tim dan mendukung penulisan, pembacaan serta penghapusan data uji. Gunakan skema, host dan port yang sama pada kedua profil. Hasil yang tidak dapat diamati tetap belum diuji.

| Skenario | Langkah dan kriteria lulus | GeckoView | WebView |
|---|---|---|---|
| Startup | Buka aplikasi. Periksa logo, dua avatar, tampilan daftar, belum ada tab yang dimuat otomatis. | Belum diuji | Belum diuji |
| Cookie dan localStorage | Tulis penanda berbeda pada A dan B. Baca bergantian, muat ulang dan restart. Masing-masing hanya melihat miliknya. | Belum diuji | Belum diuji |
| IndexedDB dan Cache Storage | Ulangi dengan nama basis data dan kunci cache sama. Perubahan A tidak mengubah B. | Belum diuji | Belum diuji |
| Service worker | Daftarkan pada lingkup yang sama dengan status berbeda. Lepas registrasi A. Pastikan B utuh. | Belum diuji | Belum diuji |
| Lokasi | Izinkan A, tolak B pada origin sama. Ulangi setelah izin OS dicabut, dengan izin lokasi perkiraan. Izin Android diperiksa terpisah. Persetujuan situs A tidak berlaku di B. | Belum diuji | Belum diuji |
| Email Muse.ai | Masuk dua akun uji, pindah 10 kali, tutup dan buka ulang aplikasi. Periksa akun yang dituju dan sesi persisten yang masih berlaku. | Belum diuji | Belum diuji |
| Google | Uji hanya bila ditawarkan dan diizinkan. Pastikan sesi kembali ke profil asal. Bila diblokir atau hanya berhasil di browser eksternal, catat tidak didukung. | Belum diuji | Belum diuji |
| Streaming dan berkas | Kirim permintaan uji, amati respons bertahap, unggah dan unduh contoh. Periksa isi berkas, pembatalan pemilih dan pemilik permintaan. | Belum diuji | Belum diuji |
| Formulir dan pemilih | Pilih satu dan beberapa opsi HTML. Putar HP saat memilih dokumen. Batalkan, lalu ulangi. Pastikan hanya dokumen dan tab asal menerima hasilnya. | Belum diuji | Belum diuji |
| TLS dan skema | Gunakan origin uji dengan sertifikat tidak valid. Pastikan koneksi gagal tanpa opsi melewati peringatan. Tolak URL HTTP serta intent eksternal. | Belum diuji | Belum diuji |
| Popup dan navigasi | Buka tautan HTTPS lewat gestur, verifikasi identitas, riwayat, Back, tutup popup dan batas tab. Tab utama tetap utuh. | Belum diuji | Belum diuji |
| Retensi popup | Biarkan popup aktif lebih dari 180 detik tanpa tekanan RAM. Tutup dan periksa draf tab pembuka. Ulangi dengan tiga tab lalu coba popup keempat. Harus ada pilihan tutup tab. | Belum diuji | Belum diuji |
| Preview dan fullscreen | Buka A, kembali ke daftar, pantau B, gulir lalu buka A. Periksa draf dan posisi halaman. Tidak ada klik situs dari preview atau reload saat sesi hidup. | Belum diuji | Belum diuji |
| Frame terlambat | Beralih cepat A → B → A. Tunggu frame lalu lepas sesi A. Periksa waktu Snapshot dan tidak ada frame silang. | Belum diuji | Belum diuji |
| Edit identitas | Batal dan simpan perubahan nama serta avatar. Periksa daftar, browser dan pemilih setelah restart tanpa pergantian akun. | Belum diuji | Belum diuji |
| Hapus A | Batalkan dahulu, lalu konfirmasi saat preview aktif. Periksa seluruh tab dan frame A hilang, B tetap dapat digunakan dan A diblokir sesudah restart. | Belum diuji | Belum diuji |
| Pembersihan lama | Verifikasi penyelesaian pembersihan penyimpanan konteks lama melalui bukti yang disediakan engine. Pisahkan hasil ini dari pengujian profil baru. | Belum diuji | Belum diuji |
| Profil pengganti | **Hapus data profil** harus menghasilkan UUID baru setelah WebView menghapus konteks lama. Periksa tampilan dan kunci A tetap ada, data situs A kosong dan B tetap utuh. **Hapus profil** harus menghilangkan kartu. Periksa juga pemulihan permintaan versi lama melalui **Buat profil pengganti**. | Belum diuji | Belum diuji |
| Gangguan | Putar perangkat, putuskan jaringan, pulihkan, hentikan proses melalui pengaturan HP, buka ulang dan uji tekanan memori. Tidak crash, tidak mengirim ulang formulir atau mencampur akun. | Belum diuji | Belum diuji |
| Privasi dan aksesibilitas | Uji recent apps, keyboard, TalkBack, font besar, status teks, dua tema sistem dan mask ikon. | Belum diuji | Belum diuji |

## Batas bukti dan keputusan

- Pada pembaruan di tempat, hanya identitas profil aktif yang diimpor. Data GeckoView terdahulu tetap terpisah dan tidak dihapus lewat WebView. Login ulang diperlukan. Tanda tangan debug antar-run bisa berbeda sehingga instalasi di tempat mungkin tidak tersedia.
- [ProfileStore](https://developer.android.com/reference/androidx/webkit/ProfileStore) menghapus profil setelah semua tabnya dihancurkan. Bila masih terkunci, UUID tetap diblokir dan diulang saat startup. Penghapusan fisik di disk berlangsung asinkron.
- Uji unduhan HTTPS langsung tanpa redirect. Cookie hanya dikirim untuk origin yang sama. Preview dari Canvas mungkin tidak menangkap video. Catat versi penyedia WebView pada tiap HP.
- Persistensi setelah proses mati bergantung pada data situs yang dipertahankan engine. Halaman dimulai lagi dari Muse.ai. Riwayat, draf, tab sementara dan frame RAM tidak dipulihkan dari disk. Status Live hanya menunjukkan pembaruan frame.
- Gugurkan kandidat jika terjadi kebocoran lintas profil. Catat kemampuan login per metode. Tunda keputusan engine bila isolasi atau pembersihan belum terbukti. Perbarui [PROGRESS.md](PROGRESS.md) dan [DECISIONS.md](DECISIONS.md) setelah bukti tersedia.

## Penyesuaian terhadap mockup

Fase 0 menggunakan dua kartu, satu preview dan dialog identitas. Toolbar dua baris menyediakan ruang untuk domain, profil dan navigasi. Logo dan avatar mengikuti aset terbaru. Peralihan instan menghindari penggunaan frame generasi lama ketika view berganti. Monitor, pembuatan massal, tipografi khusus dan animasi layar penuh menunggu tahap berikutnya. Tampilan dan aksesibilitas belum diperiksa pada HP.

## Pengamanan intent peluncur

**Prioritas tinggi.** Peluncuran kedua berisiko membuat pemilik sesi lain saat penghapusan. Perubahan khusus perutean peluncur hanya menyentuh [AndroidManifest.xml](app/src/main/AndroidManifest.xml), tanpa dependensi baru. Activity tidak memproses URL atau ekstra dari intent luar.

```diff
--- a/app/src/main/AndroidManifest.xml
+++ b/app/src/main/AndroidManifest.xml
@@ -17,3 +17,4 @@
             android:name=".MainActivity"
             android:exported="true"
+            android:launchMode="singleTask"
             android:windowSoftInputMode="adjustResize">
```

Di HP, buka profil lalu ketuk kembali ikon launcher saat aplikasi berada di latar. Pastikan tab yang sama kembali. Ulangi ketika A diblokir. Pastikan A tidak dapat dibuka kembali dan B tetap utuh. Hasil belum diuji.
