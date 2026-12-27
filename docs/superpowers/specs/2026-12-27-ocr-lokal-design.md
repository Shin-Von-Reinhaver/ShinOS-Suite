# Desain OCR Lokal ShinOS

## Tujuan
Memperbaiki fitur Ambil teks (OCR) pada ToolsWeb agar foto dan halaman PDF dapat diekstrak menjadi teks yang bisa disalin tanpa internet, tanpa API key, dan tanpa mengaktifkan permintaan jaringan WebView.

## Kondisi saat ini
- `ToolsWebScreen.kt` memblokir network loads dan hanya melayani aset lokal.
- `image-tools.html` dan `pdf-tools.html` memuat Tesseract.js 5.1.0 dari jsDelivr, sehingga mesin OCR tidak tersedia di lingkungan WebView yang sekarang.
- Keduanya menampilkan pesan yang menyuruh pengguna mengaktifkan internet, padahal kebijakan WebView memang memblokir jaringan.
- OCR PDF merender halaman PDF ke canvas sebelum memanggil OCR; OCR foto juga sudah memiliki canvas pemrosesan gambar.

## Pendekatan yang dipilih
Gunakan Google ML Kit Text Recognition v2 **bundled Latin model** pada sisi Android. Model dibundel dalam aplikasi, sehingga tidak perlu diunduh saat pertama digunakan. Dokumentasi ML Kit menyatakan model bundled tersedia segera dan dapat berjalan tanpa koneksi; ukuran model Latin sekitar 4 MB per arsitektur.

Alternatif yang dipertimbangkan:
1. Membundel Tesseract.js, worker, empat varian WebAssembly core, dan data bahasa secara manual. Ditolak untuk tahap ini karena menambah pengelolaan banyak aset biner dan konfigurasi worker.
2. Menyembunyikan OCR sampai layanan online tersedia. Ditolak karena OCR lokal sepenuhnya mungkin tanpa API key.
3. Menggunakan ML Kit bundled melalui bridge Android-WebView. Dipilih karena model ikut dalam APK, tidak membutuhkan API key, dan menghindari permintaan jaringan dari WebView.

## Perilaku produk
- OCR foto dan PDF memakai mesin lokal yang sama.
- Model pertama menargetkan skrip Latin, mencakup teks Indonesia dan Inggris; pilihan bahasa terpisah tidak dibutuhkan untuk mesin ini.
- OCR mengekstrak isi teks untuk disalin/disimpan, bukan menyalin rupa visual atau desain font dari foto.
- OCR tidak menjanjikan hasil sempurna untuk tulisan tangan, font dekoratif, foto buram, atau tata letak kompleks.
- Hasil dapat disalin atau disimpan sebagai TXT melalui alur ToolsWeb yang sudah ada.
- Tidak ada unggahan foto ke server.
- Mode online/cloud tidak dibuat aktif tanpa penyedia endpoint yang nyata dan persetujuan eksplisit pengguna. Tidak ada API key rahasia yang ditanam di APK.

## Arsitektur
- Android menyediakan satu komponen OCR lokal yang membungkus ML Kit Text Recognition Latin.
- ToolsWeb memanggil komponen tersebut melalui JavaScript interface khusus dengan token sesi, ID permintaan, dan batas ukuran payload.
- JavaScript mengirim citra hasil canvas sebagai JPEG base64; Android membatasi ukuran data dan dimensi bitmap sebelum OCR.
- Hasil dikembalikan secara asynchronous ke callback JavaScript yang terdaftar pada halaman ToolsWeb.
- WebView tetap memblokir seluruh permintaan jaringan. Tidak menambahkan akses internet untuk OCR.

## Keamanan dan batas
- Validasi token per sesi dan batas payload dilakukan sebelum decode bitmap.
- Batas dimensi/piksel mencegah alokasi bitmap yang berlebihan.
- Jangan mencatat isi gambar atau hasil OCR ke log.
- Tolak payload kosong, malformed, terlalu besar, atau gambar yang tidak dapat didekode.
- Pastikan callback gagal dengan pesan yang aman dan tidak membuat WebView macet.
- Bridge hanya dipakai oleh halaman ToolsWeb bawaan; jangan menambah bridge ke HTML pengguna yang dibuka dari file.

## Kriteria penerimaan
1. OCR foto bekerja tanpa internet pada perangkat yang telah memasang APK dengan model bundled.
2. OCR PDF bekerja tanpa internet untuk satu maupun beberapa halaman yang dipilih.
3. Tidak ada referensi CDN Tesseract yang diperlukan oleh kedua alur OCR.
4. WebView tetap memakai `blockNetworkLoads = true`.
5. OCR memberi pesan yang jelas untuk gambar kosong/rusak/terlalu besar dan kegagalan pemrosesan.
6. Teks hasil OCR tetap dapat disalin dan disimpan sebagai TXT.
7. Pengujian unit mencakup validasi payload dan pengelolaan permintaan; pengujian perangkat memverifikasi model bundled benar-benar tersedia offline.

## Bukan tujuan tahap ini
- Cloud OCR atau pengenalan font dekoratif tanpa batas.
- Mengidentifikasi nama font atau merek/typeface dari gambar.
- Menghasilkan ulang tata letak, warna, bentuk, atau desain teks asli.
- Membuka akses jaringan umum pada WebView.
