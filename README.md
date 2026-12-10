# KeeyX Native — proyek migrasi Android

Proyek Android Studio berbasis Java untuk memindahkan KeeyX dari HTML/JavaScript + Capacitor ke antarmuka dan layanan Android Native. Aplikasi native tidak memuat WebView.

## Modul yang sudah ada
- Mesin JSON, gzip save, `SaveInspector`, `SaveWorkspace`, dan `Katalog`.
- Katalog liga dan 218 logo asli; pencarian klub native dengan logo.
- Pembuka `.imlsave` melalui Android Storage Access Framework; ringkasan musim/klasemen serta ringkasan data dunia per liga, riwayat liga/karier, editor trofi musim (Juara Liga, Top Skor, Empat Besar), dan trofi/penghargaan dengan cadangan sebelum pembersihan dan empat preset kompresi save ditampilkan, file sumber hanya dibaca.
- Editor tertunda untuk manajemen skuad (tambah/keluarkan pemain, deteksi dan hapus kartu ganda dengan mempertahankan OVR terbaik, nomor dan pembacaan slot starter/cadangan), rencana latihan mingguan (5 hari + fokus), penghapusan pemain dengan pilihan record dunia, foto/avatar lokal, nama tampilan, pemulihan kondisi pemain, tipe kartu lokal dengan deteksi ID otomatis, statistik pemain, posisi utama/sekunder, 26 atribut kemampuan, gaya bermain menyerang/bertahan, umur, form pemain, tinggi/berat, kaki dominan, kewarganegaraan, CA/PA, gaji, akhir kontrak, nomor punggung dengan swap, lima slot additional skill, 64 skill bawaan beserta sinkronisasi flag game, budget klub, saldo/nama/atribut pelatih.
- Editor JSON lanjutan tersedia untuk summary, metadata, dan tabel dengan validasi struktur. Ekspor menghasilkan file `.imlsave` baru dan tidak menimpa sumber.
- Pemutar musik native dengan playlist persisten, multi-file, play/pause, next/previous, auto-next, seek, volume, shuffle, repeat, mute, timer tidur yang dikelola service (tetap aktif saat Activity ditutup), hapus/bersihkan lagu, dan bahasa Indonesia/English.
- Foreground music service dengan notifikasi kontrol; audio dapat terus berjalan ketika Activity ditutup, termasuk auto-next berbasis antrean tersimpan.
- Tombol volume mengambang native dengan izin overlay, 30 model, dan mode warna mengikuti KeeyX atau warna khusus, serta pemilih refresh rate berdasarkan mode layar yang tersedia.
- Override tipe kartu pemain lokal dengan deteksi otomatis dasar dari ID kartu.
- Splash screen Android 12+ dan ikon launcher native KeeyX.
- GitHub Actions workflow untuk audit konfigurasi native, verifikasi inti, dan build APK debug.

## Sumber referensi
Arsip sumber asli (`KeeyX-VolumE-main.zip`, `proyek-inner.zip`, `tahap1.zip`, dan `tahap2.zip`) disertakan tanpa perubahan byte di `migration_reference/source_archives/`, beserta SHA-256.

## Perlindungan data
- Arsip sumber pengguna tidak ditimpa.
- Membuka save tidak menulis kembali ke URI sumber.
- Perubahan editor disimpan di memori sampai pengguna memilih ekspor ke file baru.
- Field yang tidak diedit dipertahankan oleh patch editor.
- Uji tulis/round-trip harus menggunakan salinan save, bukan satu-satunya save asli.

## Uji yang telah dijalankan
- Korpus katalog: 7.501 kasus dibanding hasil JavaScript, 0 perbedaan. Katalog dan 218 logo: 219/219 hash cocok dengan sumber awal.
- Smoke test `PlaybackQueue`: lulus untuk next, shuffle, repeat, playlist satu lagu, dan playlist kosong.
- Smoke test `SaveInspector`: lulus pada fixture sintetis.
- Smoke test `SaveWorkspace`: lulus; sumber tidak berubah, field lain tetap terjaga, dan toggle trofi musim tervalidasi.
- XML manifest, konfigurasi native, dan penamaan artefak CI: lulus audit otomatis (`tools/verify-project.sh`).
- APK belum dibangun atau diverifikasi pada perangkat. Lihat `MIGRATION_STATUS.md` untuk modul yang belum dipindahkan.

## Build
Buka folder ini di Android Studio dengan JDK 17 dan Android SDK 35. Workflow `.github/workflows/android-native.yml` dapat membangun APK debug di GitHub Actions.

## Prinsip
Perilaku dan data lama menjadi acuan. Jangan menganggap fitur selesai hanya karena layar penggantinya sudah dibuat; bandingkan hasil dengan aplikasi sumber sebelum rilis.


## Nama aplikasi dan APK

Nama aplikasi Android yang tampil di launcher adalah **KeeyX**. Workflow Android Native menamai artefak APK hasil build sebagai **KeeyX.apk**. APK baru dapat dinyatakan siap setelah workflow build berhasil dan pengujian perangkat dilakukan.
