# Sekat · Browser Android multiprofil

**[Unduh Sekat 0.3.2 untuk Android](https://github.com/pandjiSTR/sekat/releases/download/v0.3.2/Sekat-0.3.2.apk)** · [GitHub Releases](https://github.com/pandjiSTR/sekat/releases)

APK prarilis menggunakan kunci sementara berbeda pada setiap build. Gunakan perangkat uji tanpa instalasi Sekat sebelumnya agar tidak perlu menghapus data lokal.

Mulai setiap sesi dengan [AGENTS.md](AGENTS.md) dan [PROGRESS.md](PROGRESS.md). [PRD.md](PRD.md) menjadi acuan produk, desain, privasi dan pengujian. Gunakan [SETUP.md](SETUP.md) untuk tujuh skill dan dua koneksi MCP opsional.

| Dokumen | Kapan digunakan |
|---|---|
| [DEVELOPMENT.md](DEVELOPMENT.md) | Menentukan urutan kerja, skill dan syarat selesai per fase |
| [PROGRESS.md](PROGRESS.md) | Membaca dan memperbarui checklist, bukti serta langkah berikutnya |
| [DECISIONS.md](DECISIONS.md) | Memeriksa alasan keputusan, kandidat versi dan pertanyaan terbuka |
| [CHANGELOG.md](CHANGELOG.md) | Meninjau riwayat perubahan proyek |
| [BETA.md](BETA.md) | Memakai Monitor, proteksi dan memeriksa hasil pengujian fase 2–3 |

## Mengelola profil

Tekan **+** untuk menambah satu atau banyak profil. Gunakan awalan nama, jumlah dan nomor awal untuk membuat beberapa profil dalam satu grup. Gabungan grup dan nama harus unik. Ketuk ikon kanan atas untuk daftar atau kisi. Cari berdasarkan nama, grup atau domain beranda. Tekan lama kartu atau gunakan **Pilih semua** untuk menyematkan profil yang tampil.

Ketuk kartu untuk membuka profil atau panah untuk melihat preview. Di browser, ketuk nama untuk beralih profil dan domain untuk mengubah alamat atau membuat tab. Simpan draf sebelum berpindah. **Hapus data profil** mempertahankan identitas tampilan dan kunci dengan konteks WebView baru. **Hapus profil** juga menghilangkan kartu. Keduanya menutup tab dan mengeluarkan profil dari Monitor. Jika WebView belum mengonfirmasi penghapusan, profil tetap diblokir dan aplikasi mencoba lagi setelah dibuka ulang.

## Release internal dan unduhan publik

Untuk menyediakan tautan unduh langsung di GitHub Releases, pilih `publish_test_apk` hanya setelah distribusi versi uji disetujui. Opsi ini nonaktif secara default dan tidak bisa digabung dengan `permanent`. Job publikasi mencocokkan SHA main, tag baru dan checksum APK uji. Hanya APK yang dipasang di AVD yang diunggah sebagai aset prarilis. Gunakan kode dan nama versi baru untuk setiap publikasi.

Jalankan **Sekat Release** dari GitHub Actions pada main dengan `source_sha` lengkap sesudah Sekat Android dan Sekat Emulator lulus pada commit itu. Runner membangun release dengan R8, memeriksa manifest dan alignment, memverifikasi tanda tangan serta memasang dan membuka APK dua kali pada AVD bersih. Artifact tersimpan 14 hari.

- **Sekat-0.3.2-release-internal.apk** dapat dipasang untuk uji internal. Tiap run membuat kunci sementara yang berbeda. Gunakan perangkat uji tanpa instalasi Sekat lain. Menghapus instalasi menghapus data lokal.
- **Sekat-0.3.2-unsigned** memuat APK dan AAB tanpa tanda tangan untuk proses signing tetap, SHA sumber dan checksum. Simpan kunci produksi di luar repo, log dan artifact. Periksa [panduan signing Android](https://developer.android.com/studio/publish/app-signing) sebelum distribusi.
- **Sekat-release-reports** menyimpan hasil lint, pemeriksaan peluncuran dan checksum. Tidak ada publikasi otomatis.

Runner juga membangun ulang 0.3.0 dari commit terkunci dan menandatangani kedua versi dengan kunci sementara yang sama. Uji pembaruan ini hanya berlaku di runner. APK internal lama dari run lain tidak dapat ditimpa dengan APK internal baru.

### Penandatanganan tetap opsional

Biarkan `permanent` nonaktif untuk pengujian. Sebelum mengaktifkannya, pemilik harus menyiapkan environment GitHub `sekat-signing` dengan pembatasan ke main dan persetujuan reviewer. Simpan `SEKAT_KEYSTORE_BASE64` (satu baris), `SEKAT_KEY_ALIAS`, `SEKAT_STORE_PASSWORD` dan `SEKAT_KEY_PASSWORD` hanya sebagai secrets environment itu. Isi variabel repositori `SEKAT_CERT_SHA256` dengan fingerprint SHA-256 sertifikat penanda tangan berupa 64 digit heksadesimal tanpa pemisah. Simpan cadangan kunci di tempat aman terpisah.

Tinjau SHA dan workflow sebelum menyetujui job. Job terpisah memeriksa sumber dan checksum APK serta AAB, menandatangani keduanya dan mencocokkan sertifikat APK serta alias AAB. Artifact `Sekat-0.3.2-signed` hanya dibuat jika semua pemeriksaan berhasil. Pengguna yang dapat membaca artifact dapat mengunduh biner bertanda tangan. Pastikan distribusi tersebut memang disetujui sebelum menjalankan opsi ini di repositori publik.

Kandidat ini masih memerlukan pemeriksaan login dan perangkat fisik di [PHASE0.md](PHASE0.md) serta evaluasi performa di [BETA.md](BETA.md).

## Build melalui GitHub Actions

Sekat memakai Android System WebView. Penyedia WebView harus mendukung `MULTI_PROFILE` agar profil dapat dibuka. Login ulang diperlukan setelah beralih dari GeckoView. Ikuti [PHASE0.md](PHASE0.md) untuk build dan pengujian dua profil. Periksa [PROGRESS.md](PROGRESS.md) untuk bukti terbaru.

Seluruh kompilasi, resolusi dependensi Android, lint dan tes otomatis berjalan hanya pada runner GitHub. Laptop digunakan untuk pemeriksaan teks, penyuntingan dan Git. Uji manual di HP memakai APK dari run yang sesuai.

1. Ekstrak isi paket ke root folder proyek. Buka folder di VS Code. Pastikan .github/workflows/android.yml ikut terekstrak.
2. Gunakan [MULAI.md](MULAI.md) saat memulai implementasi fase 0. Sebelum push pertama, pastikan proyek Android lengkap. [Workflow](.github/workflows/android.yml) memeriksa keberadaan `settings.gradle.kts` dan `app/build.gradle.kts` sebelum menjalankan Gradle.
3. Di Source Control, periksa perubahan, commit dan gunakan Publish to GitHub untuk repo baru atau Push untuk repo yang sudah terhubung. Pilih repo privat selama eksperimen bila diinginkan. Jangan unggah ZIP sebagai pengganti isi folder.
4. Push kode ke main/master atau buka pull request. Untuk menjalankan manual, pastikan workflow ada di branch default dan Actions aktif. Buka GitHub → Actions → Sekat Android → Run workflow. Perubahan Markdown dan mockup saja tidak memicu build otomatis.
5. Setelah run hijau, cocokkan SHA dan catat tautan run di PROGRESS.md. Buka ringkasan run → Artifacts → Sekat-debug.apk dari HP yang login ke GitHub. Artefak disimpan tujuh hari. Gunakan hanya APK dari commit tepercaya milik sendiri. Tes login dan isolasi dilakukan di HP.
6. Jika gagal, buka job debug dan berikan error pertama serta bagian Caused by yang sudah dibersihkan dari data sensitif ke Codex. Laporan Sekat-reports tersedia jika Gradle sempat membuat laporan. Push perbaikan untuk mengulang.

## Batasan

Runner baru dapat membuat kunci debug berbeda. Android bisa menolak pembaruan di atas APK sebelumnya. Gunakan akun uji dan lakukan tes persistensi pada build yang sama. Menghapus instalasi menghapus data lokal. Siapkan signing stabil terpisah sebelum distribusi beta. Workflow ini tidak memublikasikan aplikasi ke Play Store dan tidak memerlukan kunci produksi.

Periksa pemakaian menit dan penyimpanan Actions di pengaturan billing GitHub. Run lama pada branch atau PR yang sama dibatalkan ketika run baru dimulai.
Paket v1.4 menyertakan 10 pilihan avatar dan komponen Compose. Integrasi form dan penyimpanan mengikuti PRD bagian 9.
