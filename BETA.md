# Sekat · Verifikasi fase 2 dan 3

Kandidat internal. Semua pengujian otomatis hanya berjalan di GitHub Actions. Cocokkan SHA checkout dengan kedua run. Unduh hanya APK debug dari run tepercaya. Tidak ada penerbitan atau kunci rilis dalam repositori.

## Cara menggunakan

1. Tekan lama kartu profil, pilih anggota lain lalu ketuk Monitor. Menu kartu juga dapat menambah satu anggota.
2. Pada mode Fokus, ketuk thumbnail untuk menukar fokus. Ketuk kartu besar untuk mengambil alih WebView. Mode Tumpuk dan Kisi membuka profil dari kartu yang diketuk.
3. Jeda menghentikan pratinjau, bukan logout. Live membutuhkan frame terbaru milik tiket aktif. Snapshot memakai waktu tangkapan terakhir. Kartu tanpa frame tetap kosong. Keluar dari Monitor tidak menghapus profil.
4. Gunakan roda gigi untuk bahasa, tema, pengurangan gerakan dan kunci aplikasi. Menu profil menyediakan kunci individual. Simpan draf sebelum mengunci. Mengunci melepaskan sesi dan frame yang dilindungi. Android memverifikasi biometrik atau kredensial layar. Jika tidak tersedia, siapkan kunci layar Android terlebih dahulu.

## Skenario otomatis

Pada 0.3.1, satu tahap tambahan menguji **Pengaturan → Periksa perangkat** setelah pencabutan izin lokasi. Cocokkan kunci layar dengan Android, periksa flag layar dan backup serta versi aplikasi dan WebView. Pada HP, ulangi setelah mengganti izin di Android lalu kembali ke dialog. Periksa juga pembacaan label dengan TalkBack.

Uji release dimulai dengan dua peluncuran pada instalasi bersih. Di AVD yang sama, pasang ulang versi dasar 0.3.0, sematkan A saja dan ubah daftar ke kisi. Pasang versi baru dengan `adb install -r` dan cek ulang status kedua profil serta tampilan setelah dua peluncuran. Kedua versi dibangun dan ditandatangani di run yang sama. Login dan data situs di HP tetap memerlukan verifikasi tersendiri.

Sejak 0.3.0, tiga skenario tambahan menguji logout dari tab anak dan dua sisi transaksi hapus yang terputus di antara proses. Setelah seluruh tahap utama, ukur secara terpisah persistensi 50 konteks WebView baru yang belum dikunjungi. Laporkan nama yang hilang, penyimpanan kosong dan jumlah penanda yang bertahan. Penanda milik profil lain selalu menggagalkan tes. Hasil konteks tanpa kunjungan tidak menggantikan syarat lulus 50 profil aktif yang membuka dokumen satu per satu.

Untuk 50 profil, buka dokumen uji satu per satu. Periksa cookie halaman, localStorage, IndexedDB dan Cache Storage di origin yang sama. Pertahankan data B. Setelah kunjungan, tulis penanda cookie tambahan di path terpisah melalui API setiap profil. Hentikan proses sesudah flush terakhir. Sebelum membuka profil, cek seluruh nama di ProfileStore, lalu baca penanda dan dokumen dalam urutan terbalik. Jangan menyimpan nilai cookie dalam laporan. Pengujian WebView yang baru dibuat tanpa pernah membuka dokumen dicatat terpisah.

| Lingkup | Bukti yang diperlukan |
|---|---|
| JVM | 32 kasus, termasuk kapasitas, rantai tab pembuka, reset dengan kunci, timeout, pin, batas cache, tekanan memori dan callback terlambat. |
| AVD debug | 23 tahap pada satu instalasi. Uji penyimpanan A/B, tautan ke tab anak, pemulihan draf, penghapusan, Monitor, tekanan RAM, 50 konteks sebelum dan sesudah restart, pemulihan Activity dan teks 200%. |
| Privasi APK | Periksa manifest release setelah penggabungan dependensi. Validasi izin dan komponen yang diekspor, kebijakan backup, larangan HTTP dan debugging. |
| AVD pengukuran | Varian benchmark mewarisi release dengan kunci debug sementara. Sepuluh durasi dari awal proses hingga frame daftar siap, sepuluh perpindahan sampai callback visual WebView, statistik deadline serta penjumlahan PSS aplikasi dan proses WebView terisolasi pada AVD khusus. |
| Beban | 1, 3, 5 dokumen dari halaman uji sama selama 20 detik tiap skenario. Uji semua tiket masih hidup sesudah interval. Batas normal tiga, varian pengukuran lima. Estimasi baterai UID dari Android dilaporkan bila positif. NA berarti tidak tersedia. |

Pengujian tidak menyalin data akun. Hanya gambar sintetis, hasil numerik, laporan lint dan tes serta APK debug yang menjadi artifact. Emulator tidak menghasilkan bukti konsumsi fisik. Callback visual adalah perkiraan kesiapan frame, bukan pengukuran panel layar.

## Protokol optimasi setelah 32780b4

Bandingkan dua instalasi bersih dari varian startup dengan R8. Ukur masing-masing 10 kali sejak awal proses sampai frame dashboard dengan profil siap dikirim untuk ditampilkan. `plain_ms` memakai instalasi biasa. `ready_ms` memakai [Baseline Profile](https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure) bawaan APK dengan verifikasi ART speed-profile. Sampel pertama mencakup inisialisasi data. Varian benchmark untuk instrumentasi tanpa minifikasi memakai profil ART yang sama dari sumbernya. Ukur transisi selama sepuluh ekspansi dan sepuluh pembukaan fullscreen memakai jam Android dan skala animasi 1. Bedakan frame transisi dari statistik perpindahan hangat. Protokol lama mengatur skala animasi ke 0 dan mengukur startup dengan callback Compose.

### Perbandingan renderer emulator

Jalankan kedua benchmark pada API 36, empat inti, RAM 3072 MiB dan profil Pixel 6. Pertahankan skala animasi 1 dan periode tenang 30 detik setelah boot. Catat nama renderer GLES aktual dari SurfaceFlinger, resolusi dan densitas. Bandingkan SwiftShader dengan SwiftShader melalui ANGLE pada SHA yang sama, termasuk semua sampel pertama. Permintaan Lavapipe pada f87869a ternyata menghasilkan ANGLE SwiftShader, sehingga gunakan mode swangle secara eksplisit. Angka dari runner berbeda dapat dipengaruhi beban host. Durasi UI menggabungkan animasi, pengukuran, tata letak dan draw. Waktu GPU dan swap dapat tumpang tindih dengan tahap lain. Ukur setiap tahap secara terpisah.

## Pengukuran lanjutan setelah d768f64

AVD menggunakan dua inti tamu dengan resolusi, RAM dan skala animasi yang sama. Catat jumlah inti host, renderer aktual, waktu Activity, data dan komposisi sebelum commit frame dashboard. Setelah sepuluh ekspansi dan sepuluh pembukaan fullscreen, ukur sepuluh pergerakan satu kotak Android dalam jendela yang sama. Laporkan durasi dan keterlambatan asli tanpa mengurangi hasil dengan biaya pembanding.

Periksa juga WebView yang sama, penanda dokumen, penyimpanan B dan status kunci A setelah Activity dibuat ulang. Setelah pemulihan 50 profil, gunakan skala font 2,0 pada AVD debug. Periksa ukuran minimum tiga tombol utama, akses pengaturan, pencarian dan gulir ke Tim 48. Tinjau gambar large-text.png dari artifact. TalkBack dan perubahan orientasi fisik tetap membutuhkan perangkat.

## Pengukuran runner 3f24d37 · 29 Desember 2026

[Pengukuran ulang](https://github.com/pandjiSTR/sekat/actions/runs/52492737619) memakai source aplikasi 0.3.2 tanpa perubahan. Kedua thread tamu tetap memiliki akses ke empat CPU host. Sebanyak 80 worker emulator SwiftShader dan 78 worker emulator ANGLE dibatasi ke tiga CPU. Durasi median / p95 dari sepuluh sampel dalam ms.

| Backend | Biasa | ART | Sesi hangat | Terlambat ekspansi | Fullscreen | Kontrol |
|---|---|---|---|---|---|---|
| SwiftShader | 1551,5 / 2521 | 1445,5 / 1738 | 150 / 185 | 101/122 | 85/113 | 74/164 |
| ANGLE | 2389,5 / 3780 | 1704,5 / 2353 | 323 / 395 | 71/72 | 51/51 | 67/72 |

Sampel p95 instalasi biasa SwiftShader memakai 1376 ms setelah komposisi sampai pengiriman frame, ANGLE memakai 2323 ms. Waktu GPU rata-rata untuk animasi kontrol satu View mencapai 25,19 dan 51,02 ms. Pada ANGLE, p95 perpindahan melampaui target setelah pembatasan. Pulihkan penjadwalan standar untuk ANGLE. Variasi CPU host membatasi perbandingan antar-run.

## Prarilis 0.3.2 · 29 Desember 2026

[Android](https://github.com/pandjiSTR/sekat/actions/runs/52489091309) dan [Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52489091290) di c71aca3 berhasil. Dua timeout dari d4382a9 tidak berulang. Sebanyak 32 tes JVM dan 23 tahap instrumentasi lulus. WebView 133.0.6943.137 mempertahankan 50 profil yang telah membuka dokumen. Pada uji terpisah semua nama konteks tanpa kunjungan hilang setelah proses langsung dihentikan.

| Backend | Instalasi biasa median / p95 (ms) | ART median / p95 (ms) | Sesi hangat median / p95 (ms) | Frame terlambat ekspansi | Fullscreen | Kontrol |
|---|---|---|---|---|---|---|
| SwiftShader | 1947,5 / 3431 | 1727,5 / 2313 | 204,5 / 280 | 94/99 | 73/80 | 105/140 |
| ANGLE | 1683 / 3027 | 1808 / 2637 | 294 / 314 | 74/74 | 60/60 | 68/75 |

Sepuluh sampel per durasi, API 36, 1080 × 2400, skala animasi 1. Kedua AVD memakai penjadwalan standar. Untuk cold start biasa p95, waktu CPU proses 761 ms di SwiftShader dan 513 ms di ANGLE. Waktu nyata hingga pengiriman frame melebihi 1500 ms. Saat fullscreen, p95 kerja animasi, layout dan draw pada UI turun dari 105,23 menjadi 89,07 ms di ANGLE namun naik dari 44,37 menjadi 61,06 ms di SwiftShader. Pengukuran ini belum membuktikan kelancaran pada perangkat fisik.

## Release internal 0.3.1 · 29 Desember 2026

[Emulator bd5397e](https://github.com/pandjiSTR/sekat/actions/runs/52477630537) memakai API 36 x86_64, WebView 133.0.6943.137, 3072 MiB dan 2 inti AVD. Seluruh 23 tahap lulus. Termasuk verifikasi panel privasi dan 50 profil yang membuka dokumen. Pada pengukuran terpisah, 50 dari 50 nama konteks tanpa kunjungan tetap hilang sesudah proses segera dihentikan.

| Backend | Instalasi biasa median / p95 | Profil kompilasi median / p95 | Sesi hangat median / p95 | Frame terlambat expand / fullscreen |
|---|---|---|---|---|
| SwiftShader | 1804 / 3078 ms | 1865 / 2188 ms | 183 / 251 ms | 96 dari 105 / 74 dari 81 |
| ANGLE | 1904 / 2902 ms | 2158 / 2976 ms | 260 / 334 ms | 73 dari 73 / 54 dari 54 |

Setiap durasi memakai 10 sampel. Target sesi hangat tercapai pada kedua backend. Waktu startup dan frame terlambat masih perlu ditelusuri di HP.

[Release 52479317324](https://github.com/pandjiSTR/sekat/actions/runs/52479317324) lulus dua kali peluncuran bersih. APK 0.3.0 dibangun ulang dari 1220291 lalu diperbarui ke 0.3.1. Pada dua peluncuran berikutnya tampilan kisi dan pin A tetap aktif. B tetap tanpa pin. Uji ini tidak membuktikan persistensi login. APK uji memakai skema v3, ukuran 3.557.032 byte dan SHA-256 `aacb7921980b32fcd178e41614b19cf9428adc6db232a895fbdb272adf497330`. AAB ditandatangani sementara dan diverifikasi di runner. [Paket APK dan AAB](https://github.com/pandjiSTR/sekat/actions/runs/52479317324/artifacts/18127152236) untuk pengelola tidak bertanda tangan. Job kunci tetap dilewati.

## Release internal 0.3.0 · 29 Desember 2026

[Kode 6 pada 1220291](https://github.com/pandjiSTR/sekat/commit/1220291cb7d5e39f2d9b20aa34c2fc9627047ff5) lulus [build](https://github.com/pandjiSTR/sekat/actions/runs/52467776874), [pengujian emulator](https://github.com/pandjiSTR/sekat/actions/runs/52467776834) dan [pengemasan](https://github.com/pandjiSTR/sekat/actions/runs/52469254245). APK internal memakai tanda tangan sementara v3. SHA-256 `713917ae90e843c9f1192daec300f76b4e4bf4783900daa7034ae8513f2d9c70` cocok dengan digest artifact. Setelah memasang APK di emulator, CI memeriksa Profil A, Profil B, tambah profil, Pengaturan dan peluncuran ulang. Artifact release tersedia sampai 12 Januari 2027 sekitar 07.06 UTC. Penghapusan instalasi dapat menghilangkan seluruh sesi lokal. Jangan gunakan kunci internal untuk pembaruan produksi.

Hasil benchmark AVD API 36, dua inti, RAM 3072 MiB, 1080 × 2400, WebView 133.0.6943.137. Waktu median / p95 dari 10 sampel dalam ms. Kolom frame menyatakan jumlah terlambat dibagi jumlah terukur.

| Renderer | Biasa | ART | Hangat | Ekspansi | Fullscreen | Satu View |
|---|---:|---:|---:|---:|---:|---:|
| SwiftShader | 2492,5 / 3073 | 1791 / 2610 | 183 / 310 | 98/110 | 77/88 | 98/146 |
| ANGLE SwiftShader | 1939 / 2977 | 1692 / 2518 | 263 / 353 | 76/77 | 56/56 | 69/74 |

P95 perpindahan memenuhi target 350 ms hanya di SwiftShader. Startup 1500 ms dan kelancaran belum terpenuhi. Uji perangkat fisik dan kesiapan produksi tetap terbuka. Temuan registri konteks tanpa kunjungan ada di [PHASE0.md](PHASE0.md).

## Verifikasi 29 Desember 2026 · bc6c7ab

Kandidat internal 0.3.0-beta02. [Android](https://github.com/pandjiSTR/sekat/actions/runs/52369577633) dan [Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52369577721) lulus. Laporan JVM 32/32, lint 0 galat dan 11 peringatan. Manifest APK release lulus pemeriksaan izin, ekspor komponen, backup, HTTP dan debugging. Seluruh 19 tahap fungsional lulus. Lihat batas hasil 50 profil di [PHASE0.md](PHASE0.md).

API 36 x86_64, RAM 3072 MiB, dua inti AVD, empat inti host, WebView 133.0.6943.137. Waktu dalam ms dari 10 sampel per kondisi. Kolom frame menyatakan jumlah terlambat dibanding seluruh frame terukur.

| Renderer | Biasa median / p95 | ART median / p95 | Hangat median / p95 | Ekspansi | Fullscreen | Satu View |
|---|---:|---:|---:|---:|---:|---:|
| SwiftShader | 1805,5 / 2426 | 1656,5 / 1919 | 144 / 186 | 107/119 | 81/104 | 74/172 |
| ANGLE SwiftShader | 2051 / 2871 | 1362 / 2494 | 286 / 336 | 71/73 | 54/54 | 70/77 |

Target pindah sesi 350 ms tercapai. Target startup 1500 ms dan kelancaran belum tercapai. Pada beban 1/3/5 halaman selama 20 detik, frame tertua berusia 309/732/823 ms di SwiftShader dan 388/1047/1137 ms di ANGLE. Batas aplikasi biasa tetap tiga. Belum ada pengukuran konsumsi fisik atau penandatanganan produksi.

## Verifikasi 29 Desember 2026 · b315fa4

[Android](https://github.com/pandjiSTR/sekat/actions/runs/52333179209) dan [Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52333179196) lulus. Lima artifact mengacu ke SHA main. API 36 x86_64, WebView 133.0.6943.137, empat inti host, dua inti AVD, RAM 3072 MiB. Pengukuran memakai sepuluh sampel per kondisi. P95 adalah nilai maksimum dari sepuluh sampel. Skala animasi 1 pada benchmark. Angka di bawah mencakup peluncuran pertama.

| Renderer | Biasa median / p95 ms | ART median / p95 ms | Hangat median / p95 ms | Terlambat ekspansi | Fullscreen | Satu View |
|---|---:|---:|---:|---:|---:|---:|
| SwiftShader | 1937,5 / 2847 | 1783,5 / 2013 | 236 / 280 | 95/98 | 83/85 | 100/137 |
| ANGLE SwiftShader | 1707,5 / 2318 | 1490,5 / 1781 | 221,5 / 266 | 88/90 | 82/82 | 87/97 |

| Sampel p95 | Proses hingga Activity | Hingga data siap | Hingga komposisi | Hingga commit frame |
|---|---:|---:|---:|---:|
| SwiftShader biasa | 857 ms | 538 ms | 24 ms | 1428 ms |
| SwiftShader ART | 34 ms | 739 ms | 72 ms | 1168 ms |
| ANGLE biasa | 214 ms | 1562 ms | 122 ms | 420 ms |
| ANGLE ART | 241 ms | 14 ms | 1205 ms | 321 ms |

Setiap baris menjumlahkan empat interval berurutan dari peluncuran yang sama. Interval mencakup waktu menunggu penjadwalan. Pindah sesi memenuhi 350 ms pada kedua renderer. Pada 1, 3 dan 5 sesi, usia frame Live tertua setelah 20 detik berturut-turut 471/792/551 ms di SwiftShader dan 259/815/272 ms di ANGLE.

Dibanding 1ddab81, p95 instalasi biasa membaik 826 ms di ANGLE dan memburuk 1060 ms di SwiftShader. Proporsi frame ekspansi terlambat di ANGLE turun dari 100% ke 97,8%, fullscreen masih 100%. Di SwiftShader kedua proporsi meningkat, demikian juga pembanding satu View. Perubahan beban antar-runner membatasi kesimpulan sebab akibat. Target startup 1500 ms dan kelancaran belum terbukti. Langkah berikutnya adalah mengukur release di HP kelas menengah dengan trace CPU, RenderThread dan GPU, serta memeriksa TalkBack, rotasi, autentikasi dan login nyata sebelum distribusi.

## Hasil optimasi 28 Desember 2026 · 1ddab81

[Android](https://github.com/pandjiSTR/sekat/actions/runs/52330525371) dan [Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52330525374) lulus. Dua inti AVD dan empat inti host. Pengaturan, tambah profil dan tampilan daftar memenuhi 48 dp pada teks 200%. Tangkapan layar menunjukkan judul Profil, 50 profil dan avatar. Status panjang di kisi memakai elipsis. Uji pemulihan Activity memeriksa identitas WebView, dokumen, penyimpanan dan kunci profil lain.

| Renderer | Biasa median / p95 ms | ART median / p95 ms | Hangat median / p95 ms | Terlambat ekspansi | Fullscreen | Satu View |
|---|---:|---:|---:|---:|---:|---:|
| SwiftShader | 1482 / 1787 | 1111 / 1198 | 125,5 / 169 | 107/127 | 100/132 | 64/175 |
| ANGLE SwiftShader | 1778,5 / 3144 | 1923 / 2629 | 263 / 299 | 74/74 | 58/58 | 65/75 |

Pada sampel startup biasa ANGLE terlama, proses membutuhkan 1866 ms hingga inisialisasi Activity, 2793 ms hingga data siap dan 2894 ms hingga komposisi. Target 1500 ms sudah terlewat sebelum dashboard disusun. GPU pembanding satu View memakai rata-rata 46,3 ms di ANGLE. Perlu pengukuran fisik untuk memisahkan biaya host dari aplikasi.

## Hasil optimasi 28 Desember 2026 · 1e902e9

[Android](https://github.com/pandjiSTR/sekat/actions/runs/52298733855) dan [Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52298733955) lulus. SHA cocok pada kelima artifact. Build debug dan release, 28 tes JVM, lint (0 galat, 11 peringatan), 12 skenario fungsional dan kedua benchmark berhasil. Tangkapan layar Profil dan Monitor memperlihatkan judul menggantikan logo dan tulisan di kiri atas.

Setiap sel waktu berisi median dan p95 dari 10 sampel, dalam milidetik. API 36 x86_64, 1080 × 2400, 420 dpi, WebView 133.0.6943.137. Kedua renderer memakai GPU software. Startup diukur pada varian startup turunan release dengan R8, sedangkan perpindahan profil diukur lewat callback visual pada varian benchmark. APK debug yang diunggah terpisah dari kedua varian ukur.

| Renderer | Startup biasa | Startup ART | Pindah sesi hangat |
|---|---:|---:|---:|
| SwiftShader | 1563,5 / 2268 | 1124,5 / 1276 | 157 / 256 |
| ANGLE SwiftShader | 2228 / 3048 | 1528,5 / 1894 | 225 / 266 |

| Renderer | Terlambat saat pindah | Ekspansi | Fullscreen | Usia tertua 1 / 3 / 5 Live setelah 20 detik |
|---|---:|---:|---:|---:|
| SwiftShader | 21/27 | 104/122 | 82/99 | 329 / 794 / 917 ms |
| ANGLE SwiftShader | 28/28 | 73/76 | 67/67 | 286 / 799 / 171 ms |

Startup <1500 ms tercapai dengan profil ART pada SwiftShader. Perpindahan hangat <350 ms tercapai di kedua renderer. GPU membutuhkan rata-rata 34,9 ms saat ekspansi dan 29,3 ms saat fullscreen di SwiftShader, serta 51,6 dan 44,4 ms di ANGLE. Masih banyak frame terlambat. Konfirmasi dengan trace frame dan GPU pada HP kelas menengah. CI memeriksa kelengkapan sampel dan ketepatan fungsi. Kelulusan job tidak menjamin semua target waktu tercapai.

## Hasil awal 28 Desember 2026 · 32780b4

Commit [32780b4](https://github.com/pandjiSTR/sekat/commit/32780b4884ecdf10759b6505ec1a229ab22777be) cocok dengan kedua checkout dan keempat artifact. [Android](https://github.com/pandjiSTR/sekat/actions/runs/52149666280) berhasil merakit debug dan release. APK debug berukuran 32.391.948 byte. Semua 28 tes JVM lulus. Lint menghasilkan 0 galat dan 11 peringatan terkait target SDK, versi dependensi dan direktori ikon v26.

[Emulator](https://github.com/pandjiSTR/sekat/actions/runs/52149666294) menjalankan 12 tahap fungsional pada satu instalasi. Seluruhnya lulus, termasuk isolasi service worker, izin lokasi dua arah dan pencabutan izin OS. Dua profil digunakan untuk uji isolasi. Uji 50 profil mencakup pembuatan dan pemulihan metadata. Tangkapan layar Monitor memperlihatkan dua pratinjau berbeda. AVD memakai profil Pixel 6 API 36 x86_64, RAM 3072 MiB dan WebView 133.0.6943.137.

| Pengukuran pada AVD terpisah | Sampel | Median | p95 | Target awal |
|---|---:|---:|---:|---:|
| Awal proses sampai dashboard siap | 10 | 2043 ms | 4068 ms | <1500 ms |
| Pergantian sesi hangat sampai callback visual | 10 | 223 ms | 268 ms | <350 ms |

Sebanyak 25 dari 29 frame terukur melewati tenggat. Tidak ada callback yang hilang. Keberhasilan job hanya memastikan pengukuran berjalan lengkap. Startup melampaui target. Periksa waktu inisialisasi WebView dan Room serta biaya komposisi dan pengambilan frame dengan trace saat membuka dashboard, memperbesar kartu dan berpindah ke fullscreen. Ulangi pada HP kelas menengah sebelum memutuskan kelayakan rilis.

| Halaman Live | Durasi | PSS aplikasi (KiB) | PSS proses WebView (KiB) | Total (KiB) | Estimasi UID aplikasi (mAh) |
|---:|---:|---:|---:|---:|---:|
| 1 | 20.006 ms | 96.880 | 72.471 | 169.351 | 0,000857 |
| 3 | 20.005 ms | 132.451 | 112.429 | 244.880 | 0,00114 |
| 5 | 20.006 ms | 120.408 | 137.214 | 257.622 | 0,00117 |

PSS mencakup proses WebView cadangan pada AVD. Estimasi UID aplikasi tidak mencakup seluruh biaya renderer. Pertahankan batas tiga halaman pada aplikasi biasa sampai ada bukti daya dan memori di HP.

## Verifikasi sebelum distribusi

- Pada HP kelas menengah, ulangi alur [dua akun](PHASE0.md), autentikasi berhasil, gagal, batal dan terkunci setelah aplikasi masuk latar. Periksa recent apps, restart, rotasi, izin, pemilih dokumen, logout situs, jaringan dan penghapusan data. Indikasi logout terbatas pada jalur logout yang dikenali atau HTTP 401 dokumen utama.
- Uji TalkBack, font 200%, animasi dinonaktifkan, keyboard, tema terang/gelap, bahasa Indonesia/Inggris dan ikon launcher. Periksa kedua tema saat tema sistem berlawanan. Uji tekanan memori dan perpindahan fokus saat anggota baru masuk.
- Ulangi pengukuran release pada perangkat fisik minimal sepuluh kali. Target awal median dan p95 dicatat terpisah, referensi awal dashboard 1,5 detik dan sesi hangat 350 ms. Ukur daya perangkat pada beban identik. Jangan gunakan angka AVD untuk keputusan konsumsi baterai.
- Pastikan hak distribusi logo dan avatar, kebijakan privasi, pembaruan penyedia WebView, deklarasi Play dan penandatanganan produksi sebelum rilis. [Plus Jakarta Sans](https://github.com/google/fonts/tree/main/ofl/plusjakartasans) disertakan dengan [lisensi OFL](app/src/main/assets/licenses/PlusJakartaSans-OFL.txt).
