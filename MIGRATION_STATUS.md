# KeeyX Native Migration — status kerja

## Batasan wajib
- Data sumber tidak boleh berubah otomatis.
- Membuka `.imlsave` hanya membaca. Perubahan editor berada di memori dan hanya ditulis ke dokumen baru setelah pengguna memilih ekspor.
- Arsip final dibuat satu kali dalam satu ZIP setelah fitur yang dijanjikan selesai dan diuji.
- Fitur tidak dinyatakan selesai hanya karena layar penggantinya sudah dibuat.

## Inventaris fitur sumber
- Shell: splash, header, navigasi, status file, dialog, toast, pengaturan, bahasa, tema.
- Save: pilih `.imlsave`, gzip/JSON, ringkasan, perubahan tertunda, ekspor.
- Editor: ringkasan, pemain, keuangan, pelatih, sejarah.
- Pemain: atribut, skill, gaya bermain, posisi, usia/form, kebangsaan, tipe, foto/avatar, nomor punggung, deteksi kartu ganda.
- Klub/liga: nama, tema/warna, logo, pencarian logo, pemetaan klub/liga.
- Dunia/kompetisi: ringkasan dan daftar klub, jumlah pemain per klub, editor dasar nama/liga klub, ringkasan detail musim/log/pensiun/klub keluar/basis klub, jadwal dan hasil baca-saja, serta transfer klub terbatas untuk klub dalam dunia/liga aktif; inspeksi backup donor dan impor satu liga donor secara native sudah tersedia; impor otomatis massal dan transfer lintas-dunia belum dipindahkan.
- Audio: playlist, play/pause, next/previous, seek, volume, repeat/shuffle, mute, sleep timer, tambah/hapus/bersihkan lagu.
- Kontrol sistem: layanan volume mengambang, overlay, pengaturan tampilan, refresh-rate, perangkat audio.

## Yang sudah dipindahkan dan diverifikasi
- Splash screen Android 12+ dan ikon launcher KeeyX ditambahkan.
1. Mesin JSON, gzip save, dan katalog dipindahkan ke proyek Android.
2. `katalog.json` dan 218 aset logo sumber dipertahankan.
3. Korpus pembanding katalog: 7.501 kasus, 0 perbedaan dari JavaScript. Hash katalog dan seluruh 218 logo: 219/219 cocok dengan hash sumber awal.
4. `SaveInspector` membaca format save dan membuat ringkasan klub, liga, musim, putaran, peringkat, poin, rekor, dan tanggal tanpa menulis ke sumber.
5. `SaveWorkspace` menyediakan perubahan tertunda untuk statistik pemain, gaya bermain, form, posisi, atribut, skill, kontrak, kewarganegaraan, nomor punggung, kondisi, keuangan, dan pelatih.
6. Editor JSON lanjutan mendukung summary, seluruh metadata, dan tabel dengan validasi JSON serta pemeriksaan struktur dasar tabel pemain.
7. Ekspor menggunakan `ACTION_CREATE_DOCUMENT`, menghasilkan file baru dan tidak menimpa file sumber.
8. Pemilih file Android menggunakan Storage Access Framework.
9. Smoke test `SaveInspector` dengan fixture sintetis lulus.
10. Smoke test `SaveWorkspace`: file sumber tidak berubah, field yang tidak diedit tetap dipertahankan, dan koordinat formasi dapat dibaca/diubah dengan validasi.
11. Callback audio dipisahkan menjadi `NativePlayer.Listener`, tanpa callback JavaScript/WebView.
12. `MusicPlaybackService` menjadi pemilik sesi audio dan foreground notification; kontrol notifikasi jeda/stop serta auto-next ketika Activity tidak terhubung sudah disediakan. Logika antrean diuji terpisah untuk next/shuffle/repeat dan kasus playlist kosong/satu lagu.
13. Audio focus dan seek memiliki fallback untuk API 24–25.
14. UI native menyediakan pencarian klub/liga dan tampilan logo dari aset asli, ringkasan serta daftar klub dunia per liga (ID dan jumlah pemain), laporan/pembersihan arsip, empat preset kompresi save (cadangan wajib dibuat sebelum perubahan), manajemen roster dasar, pengaturan slot starter/cadangan/reserve dengan pertukaran slot otomatis, editor 11 posisi formasi (kode peran GK/CB/LB/RB/DMF/CMF/LMF/RMF/AMF/LWF/RWF/SS/CF serta koordinat X/Y) dengan validasi dan pelestarian field lain, serta deteksi/penghapusan kartu ganda dengan mempertahankan OVR terbaik.
15. Tombol volume mengambang native, izin overlay, 30 model tampilan, mode warna app/custom, dan pemilih refresh rate sesuai mode layar perangkat sudah ditambahkan.
16. Audio menyediakan popup mini-player, pemilihan multi-file, playlist persisten, play/pause, next/previous, auto-next, seek, volume, shuffle, repeat, mute, timer tidur yang dikelola service, hapus/bersihkan lagu, dan toggle bahasa Indonesia/English.
17. Impor audio disalin secara streaming ke penyimpanan privat aplikasi; file sumber tidak dimodifikasi.
18. GitHub Actions workflow ditambahkan untuk menjalankan tes inti dan membangun APK debug dengan JDK 17/Gradle 8.9. Hash SHA-256 seluruh berkas proyek dicatat pada `PROJECT_SHA256.txt`.

### Pembaruan lanjutan — editor trofi musim native
- Panel sejarah kini membaca daftar musim dari `iml_honors_v1` dan menyediakan toggle native untuk Juara Liga, Top Skor Liga, serta Empat Besar.
- Perubahan memperbarui field `trophies`, `trophy`, `is_champion`, atau `top4` sesuai struktur sumber, mempertahankan field musim lain dan metadata yang tidak dikenal.
- Jenis trofi Eropa belum ditawarkan pada kontrol ini karena memerlukan sinkronisasi dengan `iml_europe_v1`; fitur tersebut tidak diubah.
- Smoke test tambahan memeriksa pembacaan musim, ketiga toggle, penolakan tipe yang belum didukung, dan pelestarian field yang tidak diedit. `tools/verify-core.sh` lulus: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace lulus.
- UI Android belum dapat dibangun di lingkungan ini karena Gradle dan Android SDK tidak tersedia; verifikasi APK/perangkat masih wajib.

## Batasan implementasi saat ini
- Editor pemain sudah mencakup posisi utama/sekunder, 26 atribut kemampuan, gaya bermain menyerang/bertahan, umur, form pemain, tinggi/berat, kaki dominan, CA/PA, gaji, akhir kontrak, kewarganegaraan dengan sinkronisasi record dunia, pemulihan kondisi, nomor punggung dengan pertukaran otomatis, lima slot additional skill, serta skill bawaan dengan sinkronisasi flag. Penghapusan pemain tersedia dengan pilihan mempertahankan atau menghapus record dunia/relasi keuangan; foto/avatar disimpan secara lokal; nama tampilan dan tipe kartu sudah memiliki override lokal, deteksi ID, dan 9 profil kartu sumber.
- Pengelolaan klub/liga masih sebatas katalog, pencarian, logo, dan editor dasar nama/liga klub dunia; editor tema/warna/logo klub dan pemetaan liga lanjutan belum dipindahkan.
- Rencana latihan mingguan lima hari dan fokus sudah dipindahkan. Pengaturan slot starter/cadangan/reserve sudah tersedia, tetapi tampilan lapangan visual dan susunan otomatis belum dipindahkan; editor native peran dan koordinat 11 posisi sudah tersedia. Editor detail sejarah/trofi, pengubahan jadwal/hasil, impor liga dari donor, dan pengelolaan data dunia lanjutan belum dipindahkan. Inspeksi backup donor tersedia; impor satu liga donor kini menerapkan klub/pemain secara transaksional, menyesuaikan umur/kontrak berdasarkan selisih musim, serta melewati pemain pensiun dan ID/kartu duplikat. Impor otomatis massal dan validasi silang seluruh varian liga masih belum dipindahkan.
- Pengaturan bentuk/gaya tombol volume lanjutan, pengaturan tampilan lanjutan dan routing audio lanjutan belum dipindahkan.
- Popup mini-player, playlist, dan layanan audio belum diuji di perangkat Android fisik; foreground notification perlu verifikasi di Android 13–15.
- Belum ada pengujian terhadap save nyata dari pengguna.
- APK belum dibangun atau diuji pada perangkat. Lingkungan kerja ini tidak menyediakan Gradle maupun Android SDK.

## Nama rilis APK
- Label aplikasi Android pada launcher sudah `KeeyX`.
- Workflow CI kini menyalin hasil debug build menjadi `KeeyX.apk` dan mengunggah artefak dengan nama `KeeyX`.
- Penamaan artefak sudah disiapkan, tetapi APK belum dianggap final sebelum workflow Gradle berhasil dan APK diuji pada perangkat Android.

## Build dan verifikasi
Jalankan `bash tools/verify-core.sh` untuk uji inti. Buka proyek di Android Studio dengan JDK 17 dan Android SDK 35, atau gunakan workflow GitHub Actions yang disediakan untuk build APK debug. Build penuh belum diverifikasi dari lingkungan kerja ini.

## Prinsip migrasi
Perilaku dan data lama menjadi acuan. Gunakan salinan save untuk setiap uji tulis/round-trip; jangan pernah menimpa satu-satunya save asli.

## Pembaruan lanjutan — hasil pertandingan (10 Desember 2026)
- Ditambahkan pembacaan native untuk hasil pertandingan pada `my_league_state_v1.played`.
- Panel dunia menampilkan ringkasan hasil kandang/tandang, skor, dan pekan untuk maksimal 30 laga terbaru.
- Fitur ini bersifat baca-saja; data save tidak diubah saat daftar hasil ditampilkan.
- Nama klub diambil dari `iml_world_v1.clubs`, dengan fallback ID klub jika record nama tidak tersedia.
- Pemeriksaan `tools/verify-core.sh`: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace smoke test lulus.
- Belum ada verifikasi Gradle/APK/perangkat. Editor jadwal, pengubahan hasil, dan transfer klub masih belum dimigrasikan.

### Pembaruan lanjutan — jadwal liga aktif
- Ditambahkan tampilan native baca-saja untuk jadwal pertandingan mendatang dari `my_league_state_v1.schedule_v2`, dimulai dari nomor `fixture` aktif.
- Nama klub diambil dari data dunia aktif; jika tidak tersedia, ID klub tetap ditampilkan sebagai fallback.
- Tampilan dibatasi maksimal 24 pertandingan agar antarmuka tetap ringan.
- Jadwal tidak diedit atau ditulis ulang; metadata save yang tidak terkait tetap tidak disentuh.
- Verifikasi inti terbaru: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace smoke test lulus.
- Belum dilakukan build Gradle/APK atau uji perangkat. Modul transfer dan fitur dunia lanjutan masih belum selesai.

### Pembaruan lanjutan — transaksi perpindahan klub satu dunia
- Tombol perpindahan klub kini menjalankan transaksi native hanya untuk klub tujuan yang tercatat dalam dunia utama dan jadwal liga aktif. Transfer lintas-dunia/lintas-liga yang membutuhkan migrasi arsip liga tetap ditolak secara aman.
- Validasi dilakukan sebelum commit: ID klub, klub asal/tujuan, jadwal yang memuat klub tujuan, serta aturan musim (sebelum laga pertama atau setelah musim selesai). Save disalin terlebih dahulu; jika validasi gagal, save kerja asli tidak disentuh.
- Saat transaksi berhasil, record pemain kedua klub bertukar kepemilikan klub, sejumlah metadata klub yang didukung bertukar, identitas klub pada summary dan state liga diperbarui, hasil pertandingan menghitung ulang hasil dari sudut pandang klub baru, identitas pelatih/skuad/Eropa diperbarui jika record tersedia.
- Opsi dana sengaja default mempertahankan dana pengguna; nilai anggaran klub tetap mengikuti pertukaran metadata klub. Field tak dikenal dipertahankan.
- Ditambahkan uji transaksi sintetis yang memeriksa pertukaran pemain dan anggaran, identitas summary/state/pelatih, pelestarian field tak dikenal, serta bahwa byte sumber tidak berubah. `tools/verify-core.sh`: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace smoke test lulus.
- Batasan: transfer lintas-dunia, pengalihan penuh riwayat/fixture antar-liga, dan semua variasi data Eropa belum selesai; jangan gunakan tombol transfer untuk tujuan di luar jadwal liga aktif. Belum ada uji save nyata, build APK, atau uji perangkat.


### Pembaruan lanjutan — inspeksi detail dunia/kompetisi
- Ringkasan setiap record dunia kini menampilkan musim, jumlah log, data pensiun, klub yang keluar, dan jumlah klub pada basis awal (`sbase.clubs`) bila tersedia.
- Semua angka dihitung dari metadata yang dibaca; tidak ada data yang ditulis atau dinormalisasi saat membuka panel.
- Smoke test diperluas dengan fixture sintetis yang memverifikasi kelima informasi tambahan.
- `tools/verify-core.sh`: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace smoke test lulus.
- Batasan tetap: impor donor otomatis massal, transfer lintas-liga/dunia, detail sejarah/trofi, build APK, dan uji perangkat belum selesai.


### Pembaruan lanjutan — pratinjau backup donor
- Panel dunia mendapat pemilih file backup native melalui Storage Access Framework. File donor dibaca dari URI pengguna dan tidak disalin permanen atau diubah.
- Mesin save memvalidasi format `73ml-save`, lalu membaca metadata `iml_world_v1` dan `iml_world_lg_*` dari backup. Pratinjau menampilkan ID kompetisi, musim, jumlah klub, jumlah pemain, serta apakah kompetisi tersebut sudah ada pada save aktif.
- Ditambahkan smoke test donor sintetis yang memeriksa deteksi record dunia dan jumlah klub/pemain. `tools/verify-core.sh` lulus: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace smoke test lulus.
- Batasan penting: fitur ini baru inspeksi/pratinjau. Belum menyalin liga donor ke save aktif. Impor otomatis memerlukan pemetaan anggota liga, deduplikasi ID pemain/kartu, penyesuaian musim/umur/kontrak, dan transaksi atomik; tidak diaktifkan sebelum seluruh validasi itu dipindahkan.
- Belum dilakukan build Gradle/APK atau uji perangkat.


### Pembaruan lanjutan — impor satu liga dari backup donor
- `SaveWorkspace.importDonorLeague` membangun liga pada salinan save terlebih dahulu dan baru mengganti workspace setelah semua klub anggota tersedia di backup. Kegagalan validasi tidak mengubah save aktif.
- Anggota liga mengutamakan daftar klub pada save aktif; bila tidak tersedia, daftar klub dari kompetisi donor digunakan. Record klub dan field yang tidak dikenal dipertahankan.
- Pemain pensiun, ID pemain yang telah digunakan, dan kartu yang telah ada dilewati. Tanggal lahir dan field musim/kontrak numerik digeser berdasarkan selisih musim; kontrak yang lewat dipertahankan minimal sampai musim aktif.
- Panel native menyediakan pemilihan satu kompetisi yang belum ada, menampilkan hasil impor, dan menandai perubahan sebagai belum diekspor.
- Smoke test tambahan memverifikasi impor klub/pemain, pelestarian field, dan bahwa byte donor tidak berubah. `tools/verify-core.sh` lulus: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace smoke test lulus.
- Batasan: belum ada impor otomatis massal, transfer lintas-dunia, dan validasi untuk seluruh variasi struktur liga; build APK dan uji perangkat masih wajib dilakukan.

### Pemeriksaan lanjutan — informasi status di UI
- Teks informasi migrasi pada layar utama dan tampilan kaset diselaraskan dengan kemampuan yang benar-benar tersedia. Teks tidak lagi menyebut sejarah, skuad, transfer, dan kompetisi secara umum sebagai belum dimigrasikan; batasan transfer satu dunia dan impor satu liga donor tetap dijelaskan.
- `bash tools/verify-core.sh` dijalankan ulang: 7.501 kasus katalog tanpa perbedaan; PlaybackQueue, SaveInspector, dan SaveWorkspace lulus.
- Build APK tetap belum terverifikasi karena `gradle` dan `sdkmanager` tidak tersedia pada lingkungan kerja ini.

### Audit proyek otomatis
- Ditambahkan `tools/verify-project.sh` untuk menjalankan seluruh smoke test inti sekaligus memeriksa label launcher `KeeyX`, application ID, min/target SDK, deklarasi layanan audio/volume, tidak adanya kelas/integrasi WebView pada runtime, serta konfigurasi penamaan dan unggah APK di GitHub Actions.
- Workflow CI diarahkan memakai audit gabungan ini sebelum menjalankan `assembleDebug`.
- Audit lokal lulus. Ini memeriksa konfigurasi dan kode inti, bukan pengganti build Gradle, instalasi APK, atau uji perangkat.
