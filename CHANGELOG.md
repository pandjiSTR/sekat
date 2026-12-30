# Sekat · Riwayat perubahan

Catat perubahan bermakna menurut tanggal, terbaru di atas. Gunakan bagian **Belum dirilis** sampai ada rilis aktual. Saat merilis, pindahkan entri terkait ke versi dan tanggal rilis. Catat pekerjaan berjalan di [PROGRESS.md](PROGRESS.md) dan alasan teknis di [DECISIONS.md](DECISIONS.md).

## Belum dirilis

- 30 Desember 2026 · [Audit UI/UX 001](anti-slop/audit-001-2026-12-30.md). Profil menampilkan satu keterangan kompatibilitas, filter lebih ringan, navigasi dengan posisi aktif, jumlah pilihan dan sematan terpisah. Kisi menyesuaikan ukuran teks.
- Monitor kosong menyediakan pemilih profil. Mode fokus memakai lebar penuh untuk dua sesi dan membedakan tindakan layar penuh dari maju di riwayat.
- Formulir memberi petunjuk sebelum nama diisi dan memisahkan kesalahan jumlah dari rentang nomor. Dialog alamat membatasi bantuan login ke Muse.ai.

## 29 Desember 2026 · 0.3.2 · Prarilis Android

- [Prarilis 0.3.2 kode 8](https://github.com/pandjiSTR/sekat/releases/tag/v0.3.2) tersedia melalui GitHub Releases. Pramuat variasi font Compose, sinkronkan renderer dengan akhir animasi dan lepaskan penantian frame setelah pembacaan data.

- Gabungkan pembacaan awal metadata profil dan Monitor. Kurangi penggambaran latar dan pisahkan gambar transisi fullscreen dari tata letak. Catat waktu CPU aplikasi untuk sampel p95 startup.

## 29 Desember 2026 · 0.3.1 · Release internal

- Tambahkan pemeriksaan privasi perangkat tanpa akses koordinat atau data profil di Pengaturan.
- Periksa kompatibilitas pembaruan dari 0.3.0 melalui pin profil dan tampilan kisi di emulator.
- Siapkan verifikasi tanda tangan APK dan AAB dengan kunci uji sekali pakai serta job terpisah untuk kunci tetap opsional.
- [Run bd5397e](https://github.com/pandjiSTR/sekat/actions/runs/52479317324) lulus instalasi bersih dan pembaruan dengan satu kunci sementara di AVD. Kunci tetap belum digunakan.

## 29 Desember 2026 · 0.3.0 · Release internal

- Sembunyikan pratinjau seluruh profil ketika tab anak membuka jalur logout atau menerima HTTP 401 untuk dokumen utama. Buang juga hasil capture yang terlambat.
- Pulihkan pemantauan saat dialog kapasitas ditutup. Pertahankan tinggi area kartu ketika kontrol kapasitas muncul.
- Uji logout antar-tab, pemulihan transaksi hapus setelah proses terhenti dan persistensi konteks tanpa kunjungan.
- [Release internal 1220291](https://github.com/pandjiSTR/sekat/actions/runs/52469254245) menghasilkan APK uji, APK dan AAB tanpa tanda tangan. Dua peluncuran release di emulator berhasil. Kunci tetap dan validasi perangkat fisik masih diperlukan sebelum distribusi.
- Rapikan direktori ikon launcher tanpa mengganti aset. Perbaiki tes agar menunggu navigasi halaman baru pada WebView yang digunakan kembali.

## Riwayat kandidat internal

### 29 Desember 2026 · 0.3.0-beta02

- Pisahkan penghapusan data situs dari penghapusan profil. Simpan pilihan sampai WebView mengonfirmasi pembersihan dan lanjutkan setelah restart.
- Lindungi tab pembuka selama tab anak aktif. Tampilkan tab aktif dan sediakan pengelolaan tab saat kapasitas Monitor penuh.
- Tambahkan pilihan multi-select di menu kartu, label sakelar Pengaturan dan area sentuh 48 dp di Monitor.
- Tambahkan tes tautan, draf, kapasitas, tekanan memori, 50 konteks dan pemeriksaan manifest APK release.

### 28 Desember 2026 · Startup dan pengukuran grafis

- Mulai akses penyimpanan lebih awal, bagikan satu koneksi Room per proses dan siapkan tema selama pembacaan data.
- Tunda pembuatan state kisi bila daftar pendek, siapkan bitmap pratinjau sebelum tampil dan ukur animasi pembanding pada kedua renderer di CI.
- Animasikan pratinjau fullscreen dengan ImageView. Uji pembuatan ulang Activity tanpa navigasi ulang dan verifikasi akses dashboard dengan teks 200%.
- Perbesar area interaktif ikon dashboard menjadi minimal 48 dp. Baca preferensi bersamaan dengan metadata sekali saat proses dimulai. Siapkan juga bitmap dari fullscreen sebelum transisi kembali.
- Batasi waktu peluncuran dan setiap skenario instrumentasi agar CI melaporkan tahap yang terhenti.
- Gunakan satu animasi untuk membuka kartu dan memutar panah. Laporkan selisih waktu tiap tahap startup pada sampel p95 di GitHub Actions.

### 28 Desember 2026 · Optimasi tampilan

- Hilangkan logo dan nama aplikasi dari kiri atas Profil dan Monitor. Pindahkan tombol ke baris judul.
- Paralelkan pemuatan awal, sederhanakan daftar pendek, gunakan kembali wadah WebView dan tunda capture selama transisi.
- Tambahkan R8, Baseline Profile, pengukuran startup dengan dan tanpa profil ART serta statistik frame ekspansi dan fullscreen pada CI.
- Pisahkan pembaruan hitungan Monitor dari tata letak daftar. Sebar pengambilan gambar tiap kartu dan batasi lebar thumbnail kecil menjadi 320 piksel. Pertahankan ambang Live tiga detik.
- Jadwalkan capture sesuai lifecycle Android, tambahkan aturan Startup Profile dan ulangi pertanyaan identitas worker hanya bila balasan tidak diterima setelah enam detik. Kesalahan identitas tetap menggagalkan pengujian.

### 28 Desember 2026 · Fase 2 dan 3

- Tambah Monitor persisten, Fokus, Tumpuk, Kisi, kontrol jeda, hitungan Live dan Snapshot serta transisi preview.
- Tambah tema, bahasa, Plus Jakarta Sans, proteksi profil dan aplikasi, perlindungan recent apps dan pembuangan frame saat logout terdeteksi.
- Tambah skenario fungsional dan pengukuran terpisah pada emulator CI. Lihat [protokol dan batas pengujian](BETA.md).

### 28 Desember 2026 · Fase 1

- Tambahkan pembuatan satu atau banyak profil, edit grup dan beranda HTTPS, validasi nama per grup serta pin persisten.
- Tambahkan pencarian, filter, kisi, pilih banyak dan pemulihan posisi daftar. Pemilih browser mendukung pencarian dan tab baru dapat dibuka dari dialog alamat.
- Perluas pemeriksaan CI ke 23 tes JVM dan sepuluh tahap emulator termasuk migrasi Room, pembuatan dan pemulihan 50 profil.

### 27 Desember 2026 · Isolasi WebView

- Tambah pengujian service worker A/B dengan scope sama, pesan pekerja dan pemeriksaan setelah restart serta penggantian profil. Uji persetujuan dan penolakan lokasi dua arah, lalu pencabutan izin Android.

### 27 Desember 2026 · Pengujian emulator

- Tambah Sekat Emulator di GitHub Actions untuk menguji profil WebView, penyimpanan lintas proses, ketukan preview dan penghapusan individual. Simpan hasil dan dua gambar sintetis selama tujuh hari.

### 27 Desember 2026 · Android System WebView

- Ganti runtime GeckoView dengan WebView sistem dan AndroidX WebKit 1.18.0. Wajibkan dukungan profil terpisah. Impor identitas aktif saat pembaruan di tempat dan minta login ulang.
- Gunakan WebView yang sama untuk preview dan layar penuh. Sesuaikan tab, pemilih berkas, unduhan, izin lokasi perkiraan dan penghapusan per profil.
- Tambah empat tes JVM dan pemeriksaan ukuran serta isi APK di GitHub Actions.

### 17 Desember 2026 · Perbaikan build pertama

- Perbaiki deteksi SDK pada runner. Sesuaikan versi minor ke 37.2, AGP 9.4.0, Gradle 9.6.0, Kotlin dan Compose Compiler 2.5.0 serta KSP 2.3.16 setelah CI memperlihatkan persyaratan minor GeckoView.
- Selaraskan compileSdk 37, AGP 9.2.1, Gradle 9.4.1 dan Build Tools 36.0.0 dengan metadata AAR GeckoView 162 dan AndroidX. Gunakan Kotlin bawaan AGP dengan Compose Compiler 2.4.21 dan KSP 2.3.15. Versi minimum Android tetap 10.

### 17 Desember 2026 · Fase 0 sebelum CI

- Perluas pengecualian Git untuk kunci, konfigurasi kredensial dan data sesi lokal sebelum push pertama.
- Tambahkan pilihan formulir HTML, petunjuk login di situs resmi, keterangan kegagalan koneksi aman dan editor avatar untuk profil pengganti.
- Batasi popup ke tab dan origin pembuka, pertahankan tab induk ketika popup aktif, dan kedaluwarsakan status Live menurut usia frame.
- Perketat pengaturan HTTPS dan logging Gecko. Periksa izin lokasi Android dan izin situs secara terpisah. Gunakan kembali Activity peluncur dan tunggu penyalinan berkas profil berhenti sebelum menghapus cache.
- Tambahkan empat tes JVM untuk popup dan usia frame. Workflow mencatat kedua SHA Git, memeriksa hasil 16 tes serta jumlah APK, dan menghitung SHA-256 APK.
- Perluas [matriks pengujian](PHASE0.md). Belum ada hasil kompilasi, CI atau HP.

### 16 Desember 2026 · Fase 0 siap untuk CI pertama

#### Ditambahkan

- Proyek Gradle Kotlin DSL, modul Android `:app`, tema terang/gelap, Activity Compose, pembatasan backup dan proteksi recent apps.
- Dua profil Room, editor nama dan avatar bawaan, runtime GeckoView per proses dan konteks persisten per UUID.
- Navigasi HTTPS, perpindahan profil, popup, pemilih dokumen, unduhan, perizinan lokasi dan halaman Muse.ai asli.
- Preview hanya-baca, penggunaan ulang sesi fullscreen, cache RAM, pin, pelepasan sesi dan antrean penghapusan per profil.
- Dua belas tes unit JVM dan [matriks pengujian fase 0](PHASE0.md). Hasil CI, login, isolasi dan penghapusan pada perangkat masih belum diuji.

#### Diubah

- Manifest dilengkapi dengan mempertahankan ikon launcher. Workflow debug dan aset asli tetap utuh.

### 16 Desember 2026 · Context7

- [Panduan Codex](SETUP.md) menjelaskan cara masuk dan memeriksa Context7 global melalui OAuth. Konfigurasi MCP proyek tetap sama.

### 16 Desember 2026 · Persiapan pengembangan

#### Ditambahkan

- [Roadmap](DEVELOPMENT.md) fase 0–3, pemetaan tujuh skill dan kriteria penerimaan.
- [Checklist](PROGRESS.md) per fase, bukti per commit, penghambat dan catatan sesi.
- [Catatan keputusan](DECISIONS.md) tentang lingkungan build, kandidat dependensi, isolasi, penghapusan, retensi dan identitas visual.
- [Aturan Git](.gitattributes) untuk menjaga akhir baris LF pada salinan skill agar checksum stabil setelah checkout di Windows.

#### Diubah

- [AGENTS.md](AGENTS.md) mewajibkan pembacaan dan pembaruan progres pada setiap sesi pengembangan.
- [README.md](README.md), [SETUP.md](SETUP.md) dan [MULAI.md](MULAI.md) menyelaraskan alur mulai, status MCP, pelacakan SHA dan batas fase 0.
- [.gitignore](.gitignore) mengecualikan berkas kunci PKCS#12, heap dump dan log lokal.

PRD v1.4, source code, manifest, desain, aset, salinan skill, konfigurasi MCP dan workflow Android tetap utuh. Belum ada rilis aplikasi.
