# Sekat · Verifikasi fase 2 dan 3

Kandidat internal. Semua pengujian otomatis hanya berjalan di GitHub Actions. Cocokkan SHA checkout dengan kedua run. Unduh hanya APK debug dari run tepercaya. Tidak ada penerbitan atau kunci rilis dalam repositori.

## Cara menggunakan

1. Tekan lama kartu profil, pilih anggota lain lalu ketuk Monitor. Menu kartu juga dapat menambah satu anggota.
2. Pada mode Fokus, ketuk thumbnail untuk menukar fokus. Ketuk kartu besar untuk mengambil alih WebView. Mode Tumpuk dan Kisi membuka profil dari kartu yang diketuk.
3. Jeda menghentikan pratinjau, bukan logout. Live membutuhkan frame terbaru milik tiket aktif. Snapshot memakai waktu tangkapan terakhir. Kartu tanpa frame tetap kosong. Keluar dari Monitor tidak menghapus profil.
4. Gunakan roda gigi untuk bahasa, tema, pengurangan gerakan dan kunci aplikasi. Menu profil menyediakan kunci individual. Simpan draf sebelum mengunci. Mengunci melepaskan sesi dan frame yang dilindungi. Android memverifikasi biometrik atau kredensial layar. Jika tidak tersedia, siapkan kunci layar Android terlebih dahulu.

## Skenario otomatis

| Lingkup | Bukti yang diperlukan |
|---|---|
| JVM | 28 kasus, termasuk kapasitas, timeout, pin, batas cache, tekanan memori, penguncian dan callback terlambat. |
| AVD debug | Sepuluh tahap terdahulu dan dua tambahan pada satu instalasi. Uji dua frame berbeda pada origin sintetis, tiga tata letak, fokus, jeda, fullscreen, kembali, keluarkan tanpa menghapus data, preferensi, proteksi frame dan pemblokiran setelah restart. |
| AVD pengukuran | Varian benchmark mewarisi release dengan kunci debug sementara. Sepuluh durasi dari awal proses hingga frame daftar siap, sepuluh perpindahan sampai callback visual WebView, statistik deadline serta penjumlahan PSS aplikasi dan proses WebView terisolasi pada AVD khusus. |
| Beban | 1, 3, 5 dokumen dari halaman uji sama selama 20 detik tiap skenario. Uji semua tiket masih hidup sesudah interval. Batas normal tiga, varian pengukuran lima. Estimasi baterai UID dari Android dilaporkan bila positif. NA berarti tidak tersedia. |

Pengujian tidak menyalin data akun. Hanya gambar sintetis, hasil numerik, laporan lint dan tes serta APK debug yang menjadi artifact. Emulator tidak menghasilkan bukti konsumsi fisik. Callback visual adalah perkiraan kesiapan frame, bukan pengukuran panel layar.

## Verifikasi sebelum distribusi

- Pada HP kelas menengah, ulangi alur [dua akun](PHASE0.md), autentikasi berhasil, gagal, batal dan terkunci setelah aplikasi masuk latar. Periksa recent apps, restart, rotasi, izin, pemilih dokumen, logout situs, jaringan dan penghapusan data. Indikasi logout terbatas pada jalur logout yang dikenali atau HTTP 401 dokumen utama.
- Uji TalkBack, font 200%, animasi dinonaktifkan, keyboard, tema terang/gelap, bahasa Indonesia/Inggris dan ikon launcher. Periksa kedua tema saat tema sistem berlawanan. Uji tekanan memori dan perpindahan fokus saat anggota baru masuk.
- Ulangi pengukuran release pada perangkat fisik minimal sepuluh kali. Target awal median dan p95 dicatat terpisah, referensi awal dashboard 1,5 detik dan sesi hangat 350 ms. Ukur daya perangkat pada beban identik. Jangan gunakan angka AVD untuk keputusan konsumsi baterai.
- Pastikan hak distribusi logo dan avatar, kebijakan privasi, pembaruan penyedia WebView, deklarasi Play dan penandatanganan produksi sebelum rilis. [Plus Jakarta Sans](https://github.com/google/fonts/tree/main/ofl/plusjakartasans) disertakan dengan [lisensi OFL](app/src/main/assets/licenses/PlusJakartaSans-OFL.txt).
