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

## Cara Build APK & Auto-Connect ke Repo yang Sama (Khusus Pribadi — Tanpa Setup di APK!)

Project ini sudah menyatukan **APK Android + workflow render video (`.github/workflows/render-video.yml`) + engine render** di dalam **satu repository yang sama**.

### Langkah Sekali Saja (Otomatis Terhubung Saat APK Dibangun):
1. Push project ini ke repository GitHub pribadi Anda (disarankan **Private**).
2. Buat 1 **Personal Access Token (Classic)** di **GitHub → Settings → Developer settings → Personal access tokens (classic)** dengan centang scope **`repo`** dan **`workflow`**, lalu salin tokennya (`ghp_...`).
3. Di repository GitHub Anda, buka **Settings → Secrets and variables → Actions → New repository secret**:
   - Name: **`KINETICODE_PAT`**
   - Secret: tempel token `ghp_...` Anda → **Add secret**.
4. Buka tab **Actions** → pilih **Build Android APK (KinetiCode)** → klik **Run workflow** (atau otomatis jalan saat push).
   - Workflow otomatis mengisi **Username, Nama Repo, Branch, dan Token (`KINETICODE_PAT`)** dari repository yang sama langsung ke dalam APK saat build!
5. Setelah selesai, unduh artifact **`KinetiCode-APK-debug`**, ekstrak, dan install `KinetiCode-debug.apk` di HP Anda.
   - Begitu APK dibuka, **GitHub & workflow render sudah langsung terhubung otomatis** — Anda tinggal pilih lagu/video, tempel LRC, lalu klik **Render Video Otomatis**!
   - *(Catatan keamanan: Karena token pribadi tertanam di APK hasil build ini, **jangan bagikan file APK ini ke publik atau orang lain**.)*
   - *(Alternatif di AI Studio: Anda juga bisa mengisi `GITHUB_OWNER`, `GITHUB_REPO`, `GITHUB_BRANCH`, `GITHUB_PAT` lewat panel **Secrets** di AI Studio lalu generate APK dari menu Settings.)*

---

## Cara Menggunakan Aplikasi (Serba Otomatis — 3 Langkah)

Semua pengaturan (bahasa kode, efek kamera 3D, efek Hero Zolly/IntelliSense/Squiggle, judul di editor, dan kualitas TikTok HD 60fps) berjalan **100% otomatis**:

### Langkah 1 — Pilih Lagu atau Video Backsound (Tab Buat)
1. Buka tab **Buat**.
2. Ketuk **Pilih Video** (`.mp4`/`.mov` potongan video) atau **Pilih Musik** (`.mp3`/`.wav`/`.m4a`).
3. Durasi klip dan judul lagu terdeteksi secara otomatis.

### Langkah 2 — Tempel Lirik LRC (Auto-Sync ke Awal Lagu)
1. Masih di layar yang sama, ketuk **Tempel LRC** (langsung menempel dari clipboard) atau **File .LRC** untuk memilih file `.lrc`/`.srt`.
2. **Sinkronisasi Waktu Otomatis**:
   - Jika timestamp LRC sudah berada di dalam durasi klip Anda, **waktu awal tetap dihitung persis dari `00:00` saat lagu mulai** (intro musik tetap terjaga, lirik masuk tepat sesuai lagunya).
   - Jika Anda memotong bagian tengah/reff lagu (misal klip 30 detik) lalu menempel potongan LRC bertimestamp `[01:42.50]`, aplikasi otomatis menggesernya ke awal potongan lagu (`00:00`) dengan jarak antar baris tetap presisi.
   - Prefiks kode (`await sing(`) diketik sepersekian detik lebih awal sehingga teks lirik mulai muncul tepat pada milidetik vokal masuk.
3. Anda bisa menekan tombol **Play** pada panel *Cek Sinkronisasi Lagu* untuk langsung mendengar & melihat baris lirik menyala real-time (tersedia juga tombol tipis `-0.2s / +0.2s` bila ingin koreksi halus).

### Langkah 3 — Pilih Render Langsung di HP (Cepat) atau GitHub Actions
Anda kini memiliki **2 pilihan render**:
1. **Render Langsung di HP (Cepat — Tanpa GitHub)**:
   - Memakai **GPU WebGL2 + Hardware H.264 MediaCodec + MediaMuxer AAC** langsung di HP Anda (engine VS Code 3D OLED yang sama persis, dilengkapi live preview!).
   - Selesai jauh lebih cepat (~25–45 detik untuk klip 30 detik), otomatis tersimpan ke Galeri (`Movies/KinetiCode/`), dan langsung bisa diputar lewat tombol **Putar**.
2. **Render Cloud GitHub Actions (60fps TikTok HD)**:
   - Mengunggah backsound via **Upload 4x Multi-Thread** dan merender di cloud dengan kualitas **60fps TikTok HD Anti-Burik**, lalu bisa langsung diunduh ke Galeri di tab **Hasil** lewat tombol **Download MP4 Langsung (6x Turbo)**.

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
