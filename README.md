# KinetiCode — Android Studio untuk Render Video Lirik VS Code 3D di GitHub Actions

**KinetiCode** adalah aplikasi Android untuk membuat video lirik bergaya **VS Code 3D Curved OLED Monitor Kinetic Coding Typography** (`1080×1920`, `60fps / 120fps`, + output **TikTok HD 60fps Anti-Burik**) yang proses rendernya berjalan otomatis di **GitHub Actions**.

Di dalam APK Android, Anda cukup:
1. Memilih file **video** (`.mp4`/`.mov`) atau **musik** (`.mp3`/`.wav`/`.m4a`).
2. Memasukkan **lirik beserta timestamp** (paste LRC/SRT, import file, edit manual, atau *Tap Sync* sambil memutar audio).
3. Menekan **Upload & Render di GitHub Actions** — lalu mengambil hasil video `.mp4` yang sudah selesai dirender langsung dari tab **Renders** atau halaman **GitHub Actions** repository Anda.

---

## Fitur Utama

- **Pilih Video atau Musik Langsung di APK**:
  - **Pilih Video** menggunakan Android Photo Picker (tanpa izin penyimpanan luas) — audio diekstrak otomatis oleh FFmpeg saat render di GitHub Actions.
  - **Pilih Musik** mendukung `.mp3`, `.wav`, `.m4a`, dan `.ogg`, lengkap dengan pemutar audio internal di aplikasi.
- **Lyric Timestamp Editor + Tap Sync**:
  - Mendukung paste & import format **LRC** (`[00:12.40] lirik`), **SRT**, rentang waktu (`00:01.20 - 00:04.10 | lirik`), dan teks per baris.
  - **Mode TAP SYNC**: putar lagu di APK dan ketuk tombol `TAP SYNC` di setiap frasa untuk mencatat timestamp `t0`/`t1` secara real-time.
  - Kontrol efek per baris: `HERO · Zolly` (Hitchcock dolly-zoom + warna merah emosional), `IntelliSense` (popup autocomplete 3D), `Squiggle` (garis merah error), `Live Replace`, dan `Diagnostic Badge`.
- **Full-Color One Dark Pro & Kamera 3D Graph-Editor**:
  - Pilihan skin bahasa: **TypeScript (`.ts`)**, **Rust (`.rs`)**, **Python (`.py`)**, **Kotlin (`.kt`)**, dan **JavaScript (`.js`)**.
  - Preset kamera: **Calm (About You)**, **Bolder (Berani)**, dan **Sedikit Menjauh (+12%)**.
  - Grade **Dark Cinema OLED** dengan teks tetap **full color** (`darkDesat = 0.0`), *Filmed Monitor FX*, dan *Optical Pro-Mist Blur*.
- **Integrasi Penuh GitHub Actions**:
  - **Install Skill 1-Klik**: otomatis memasang `.github/workflows/render-video.yml` beserta engine (`studio/engine.js`, `extract_audio_beats.mjs`, `render_120fps.mjs`, `tiktok_prep.mjs`) ke repository GitHub Anda dalam 1 commit atomik.
  - **Pantau & Simpan Video MP4**: lihat antrian/status workflow langsung di tab **Renders**, ekstrak isi artifact GitHub Actions, dan simpan file `.mp4` hasil render langsung ke perangkat Anda.
  - **Export Kit `.ZIP`**: opsi offline jika ingin mengunggah paket render ke GitHub secara manual.

---

## Cara Mendapatkan / Build APK KinetiCode

Ada **2 cara** untuk mendapatkan file `.apk` KinetiCode agar bisa langsung di-install di HP Android:

### Cara 1 — Build Otomatis via GitHub Actions (Sudah Disediakan!)
Project ini sudah dilengkapi workflow **`.github/workflows/build-apk.yml`**.
1. Push project ini ke repository GitHub Anda (atau ekstrak ZIP lalu push ke GitHub).
2. Buka tab **Actions** di repository GitHub → pilih workflow **Build Android APK (KinetiCode)**.
3. Workflow berjalan otomatis setiap ada push kode Android, atau Anda bisa klik **Run workflow** kapan saja (pilih `debug` agar langsung bisa di-install tanpa perlu setup keystore).
4. Setelah selesai (centang hijau), buka run tersebut → gulir ke **Artifacts** → unduh **`KinetiCode-APK-debug`**, ekstrak, lalu install `KinetiCode-debug.apk` di HP Android Anda.
   - *(Opsional)* Jika ingin build versi `release` bertanda tangan produksi, tambahkan GitHub Secrets `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD`, lalu jalankan workflow dengan `build_type = release`.
   - Workflow ini otomatis mengabaikan folder `jobs/**` dan `studio/**`, sehingga aman dipakai di repository yang sama dengan workflow render video (`render-video.yml`).

### Cara 2 — Generate APK Langsung dari Google AI Studio
Anda juga dapat langsung membuat file APK/AAB dari menu **Settings** di Google AI Studio tanpa menunggu GitHub Actions.

---

## Persiapan Awal (Sekali Saja)

### 1. Buat Repository GitHub
1. Buka [github.com/new](https://github.com/new) dan buat repository baru (bisa **Private** maupun **Public**), misalnya `kineticode-renders`.
2. **Penting**: centang **Add a README file** agar branch default (`main`) sudah memiliki minimal 1 commit awal.

### 2. Buat Personal Access Token (PAT)
Agar APK bisa mengunggah media, memasang workflow, memicu render, dan mengunduh hasil video dari GitHub Actions:

- **Opsi A — Classic Token (paling mudah)**:
  1. Buka **GitHub → Settings → Developer settings → Personal access tokens → Tokens (classic)** → **Generate new token (classic)**.
  2. Centang scope **`repo`** dan **`workflow`**.
  3. Generate lalu salin token (`ghp_...`).

- **Opsi B — Fine-Grained Token**:
  1. Pilih repository target Anda.
  2. Berikan izin **Read and write** pada: **Contents**, **Actions**, dan **Workflows**.

### 3. Hubungkan & Install Skill dari APK
1. Buka aplikasi **KinetiCode**, masuk ke tab **GitHub**.
2. Isi **GitHub Username / Owner**, **Nama Repository**, **Branch** (`main`), dan **Personal Access Token (PAT)**.
3. Ketuk **Test Koneksi** untuk memastikan repository terbaca.
4. Ketuk **Install Skill**. Aplikasi akan otomatis mengunggah:
   - `.github/workflows/render-video.yml`
   - `studio/package.json`
   - `studio/engine.js`, `studio/index.html`, `studio/server.mjs`
   - `studio/scripts/extract_audio_beats.mjs`
   - `studio/scripts/render_120fps.mjs`
   - `studio/scripts/tiktok_prep.mjs`

---

## Cara Menggunakan Aplikasi untuk Render Video

### Langkah 1 — Pilih Video atau Musik (Tab Studio)
1. Buka tab **Studio**.
2. Ketuk **Pilih Video** (untuk `.mp4`/`.mov` dari galeri — misalnya video TikTok/Reels yang ingin diambil audionya) atau **Pilih Musik** (untuk file `.mp3`/`.wav`/`.m4a`).
3. Durasi klip dan preview audio/thumbnail akan muncul otomatis. Anda bisa langsung memutar audionya untuk mengecek klip.

### Langkah 2 — Isi Lirik & Timestamp (Tab Lyrics)
1. Pindah ke tab **Lyrics**.
2. Pilih salah satu cara input lirik:
   - **Paste LRC**: tempel lirik ber-timestamp format LRC, contoh:
     ```text
     [00:01.20] Do you think I have forgotten
     [00:04.60] About you
     ```
   - **Import File** (ikon folder): buka file `.lrc` atau `.srt` dari HP.
   - **Tambah Manual + TAP SYNC**: tambahkan baris lirik, tekan tombol **Play** pada bar audio di atas, lalu ketuk tombol **TAP SYNC** tepat saat setiap baris mulai dinyanyikan.
3. Aktifkan efek di tiap baris jika diinginkan (`HERO · Zolly`, `IntelliSense`, `Squiggle`, atau edit untuk menambahkan `Live Replace` & `Badge`).

### Langkah 3 — Atur Gaya IDE & Kamera (Tab Studio)
1. Kembali ke tab **Studio**.
2. Isi **Judul Lagu** (judul ini dipakai sebagai brand native di titlebar, explorer, status bar, dan monitor chin VS Code — tanpa watermark seller).
3. Pilih **Bahasa Pemrograman** (`TS`, `RS`, `PY`, `KT`, `JS`), **Preset Kamera** (`Calm`, `Bolder`, atau `Sedikit Menjauh`), dan opsi **Master FPS** (`60 FPS` lebih cepat di GitHub Actions, `120 FPS` untuk kualitas master maksimal + konversi otomatis 2:1 shutter blend ke TikTok HD 60fps).
4. Cek **Preview Kode OLED** atau ketuk **Lihat choreography.js** untuk memeriksa hasil kompilasi sebelum render.

### Langkah 4 — Kirim Render ke GitHub Actions (Upload 4x Multi-Thread)
1. Ketuk tombol **Upload & Render di GitHub Actions**.
2. APK akan otomatis memakai metode **Upload 4x Multi-Thread**:
   - File media berukuran besar (`> 3 MB`) dipecah menjadi beberapa bagian 2 MB dan diunggah secara paralel lewat 4 koneksi sekaligus bersama `choreography.js` & `job.json`, lalu digabungkan kembali secara otomatis oleh workflow di GitHub Actions.
   - Memicu workflow **Render KinetiCode Video** (`workflow_dispatch`) secara otomatis.

### Langkah 5 — Download Hasil Render Langsung di APK (Download 6x Multi-Thread)
1. Buka tab **Renders** di APK dan ketuk tombol **Refresh** (ikon panah melingkar).
2. Status render akan tampil secara live: `ANTRIAN` → `SEDANG RENDER...` → `SELESAI · SUKSES`.
3. Setelah selesai, ketuk tombol hijau **Download MP4 Langsung (6x Turbo)**:
   - APK akan mengunduh artifact dari GitHub Actions menggunakan **6 koneksi HTTP Range paralel** secara bersamaan (lengkap dengan indikator persentase & kecepatan `MB/s`).
   - File `.mp4` hasil render (`*_vscode_TIKTOK_HD_60FPS.mp4` & `*_vscode_120fps_fhd.mp4`) otomatis diekstrak dan langsung disimpan ke Galeri HP (`Movies/KinetiCode/`), lalu bisa langsung diputar lewat tombol **Putar** di APK!
   - Anda juga tetap bisa mengetuk **Detail Artifact** untuk memilih file satuan / `.ZIP`, atau ikon browser untuk membuka halaman **GitHub Actions**.

---

## Hasil Output di GitHub Actions Artifacts

Setiap job render menghasilkan satu paket artifact `kineticode-<slug>-<job_id>` yang tersimpan selama 14 hari di tab **Actions** repository Anda, berisi:

| File | Spesifikasi | Kegunaan |
| :--- | :--- | :--- |
| `<slug>_vscode_TIKTOK_HD_60FPS.mp4` | `1080×1920`, `60fps CFR`, H.264 High L4.2, Rec.709, `aq-mode=3`, FastStart (`<72 MB`) | Upload langsung ke TikTok / Reels / Shorts agar tajam dan anti-burik |
| `<slug>_vscode_<fps>fps_fhd.mp4` | `1080×1920`, `60/120fps`, H.264 High CRF 14, AAC 320kbps | Arsip master kualitas tertinggi |
| `qa_contact_sheet.jpg` | Grid 6×2 (12 cuplikan frame sepanjang lagu) | Preview cepat hasil render tanpa membuka video |

---

## Tips & Troubleshooting

- **Batas ukuran upload dari APK**: GitHub API mendukung blob biner, namun untuk stabilitas upload dari HP batas aman di APK adalah **45 MB**. Jika memakai file video `.mp4` yang besar, disarankan memotong klip atau memakai file `.mp3`.
- **Gagal HTTP 403 / 404 saat dispatch workflow**: pastikan PAT Anda memiliki scope **`workflow`** (Classic PAT) atau izin **Actions + Workflows: Read & Write** (Fine-Grained PAT), dan repository tidak kosong (sudah ada branch `main`).
- **Estimasi waktu render di GitHub Actions (`ubuntu-latest`)**: menggunakan software WebGL2 (SwiftShader), mode **60 FPS** sekitar 2× lebih cepat dibanding **120 FPS** dan tetap menghasilkan video `TIKTOK_HD_60FPS.mp4` yang mulus dan tajam.
- **Mode Offline / Manual**: jika belum ingin memasukkan PAT di APK, ketuk **Export Kit Lengkap (.ZIP)** di tab Studio, lalu ekstrak dan push isinya ke repository GitHub Anda, kemudian jalankan workflow secara manual lewat tab **Actions → Render KinetiCode Video → Run workflow**.
