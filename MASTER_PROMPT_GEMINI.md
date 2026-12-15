# MASTER PROMPT — On-Demand Android Location Tracker (Self-Use)

> Salin seluruh isi file ini ke Gemini (atau LLM coding lain). Dokumen ini berperan sebagai PRD + tech spec sekaligus instruksi build.

---

## 0. ROLE & INSTRUKSI UNTUK AI

Kamu adalah senior Android engineer + backend engineer yang akan membangun aplikasi internal untuk **penggunaan pribadi satu orang** (bukan produk publik, bukan untuk dipublikasikan di Play Store). Baca seluruh dokumen ini sampai habis sebelum mulai coding. Kalau ada bagian yang ambigu atau kamu perlu asumsi, **tanyakan dulu ke saya sebelum menulis kode**, jangan menebak diam-diam untuk hal yang mempengaruhi keamanan atau arsitektur inti. Output akhir yang diharapkan: source code lengkap (Android app + backend function), siap di-build, dengan instruksi setup step-by-step.

---

## 1. PROBLEM STATEMENT

Saya (pemilik HP) ingin bisa mengecek lokasi HP Android saya sendiri **kapan saja saya minta**, lewat perintah di Telegram, dengan respons cepat (idealnya <10 detik), tanpa aplikasi tersebut harus polling terus-menerus di background (supaya hemat baterai dan tidak makan resource saat idle).

**Bukan** kebutuhan tracking 24/7 kontinu/logging — ini on-demand, trigger manual tiap kali butuh.

---

## 2. GOALS & NON-GOALS

### Goals
- Saya kirim pesan tertentu (misal `/lokasi`) ke bot Telegram saya sendiri
- HP Android saya menerima trigger tersebut (via push, bukan polling)
- HP mengambil lokasi GPS saat itu juga dan mengirim balik link Google Maps ke chat Telegram yang sama
- Setup awal (install + permission) boleh butuh beberapa langkah manual, TAPI setelah itu app jalan otomatis di background tanpa perlu dibuka lagi
- Hanya saya (chat_id Telegram saya) yang bisa trigger — pesan dari orang lain diabaikan

### Non-Goals (JANGAN dibangun)
- TIDAK ada continuous/periodic location logging
- TIDAK ada UI tracking history/peta di dalam app (cukup kirim ke Telegram)
- TIDAK untuk didistribusikan ke Play Store atau pengguna lain
- TIDAK ada fitur yang menyembunyikan app dari app drawer/pengaturan Android (app tetap terlihat normal di Settings, hanya tidak butuh dibuka manual setelah setup)

---

## 3. TECH STACK

### Android App
- **Bahasa**: Kotlin
- **Min SDK**: 26 (Android 8.0) — karena foreground service & background execution constraints baru stabil dari sini
- **Target SDK**: versi terbaru yang tersedia saat build (cek level API Android terbaru yang di-support Google Play saat ini — JANGAN asumsikan versi tertentu, Gemini harus cek rilis Android API level terbaru)
- **Location**: `FusedLocationProviderClient` (Google Play Services Location, `com.google.android.gms:play-services-location`)
- **Push notification**: Firebase Cloud Messaging (FCM) — `com.google.firebase:firebase-messaging`
- **HTTP client**: Retrofit + OkHttp (atau `HttpURLConnection` kalau ingin minim dependency)
- **Background execution**: Foreground Service (tipe `location`), dipicu dari `FirebaseMessagingService.onMessageReceived()`
- **Build system**: Gradle (Kotlin DSL, `build.gradle.kts`)

### Backend (relay trigger)
- **Pilihan A (direkomendasikan)**: Firebase Cloud Functions (Node.js/TypeScript, 2nd gen) — menerima webhook dari Telegram, lalu kirim FCM push via Firebase Admin SDK
- **Pilihan B**: Next.js API Route (kalau saya ingin pakai server Next.js saya sendiri yang sudah ada) — logic sama, tinggal deploy sebagai API endpoint di domain saya sendiri

> Gemini: tanyakan ke saya pilihan A atau B sebelum mulai, karena ini menentukan struktur project backend.

### Infra / Services
- **Firebase project** (gratis, Spark plan cukup untuk use-case ini): Cloud Messaging + opsional Firestore (menyimpan device token & config)
- **Telegram Bot** (via @BotFather) dengan **webhook** (bukan polling) di-set ke endpoint backend

---

## 4. ARSITEKTUR & DATA FLOW

```
[Saya, Telegram app] 
      | kirim "/lokasi"
      v
[Telegram Server] 
      | webhook POST (karena bot sudah di-setWebhook)
      v
[Backend Function] --validasi chat_id-- 
      | panggil Firebase Admin SDK: send FCM data message
      v
[FCM Server (Google)]
      | push (high priority, data message)
      v
[Android App - FirebaseMessagingService.onMessageReceived]
      | start Foreground Service (notifikasi singkat "Mengambil lokasi...")
      v
[FusedLocationProviderClient] --dapat lat/lon--
      | HTTP POST langsung ke Telegram Bot API sendMessage
      v
[Telegram Server] --> [Saya terima balasan link Google Maps]
```

Catatan desain penting:
- Backend **tidak** perlu menyimpan riwayat lokasi — dia cuma relay trigger
- Android app yang langsung kirim hasil ke Telegram (bukan lewat backend lagi) — mengurangi satu hop, lebih cepat
- FCM data message harus di-set `priority: high` agar OS tetap mengirim meski app di-background/Doze (meski tetap ada kemungkinan delay beberapa detik di beberapa OEM — ini batasan OS, bukan bug)

---

## 5. FUNCTIONAL REQUIREMENTS

**FR1 — Registrasi device token**
Saat app pertama kali dibuka, app mendapat FCM registration token dari Firebase SDK, lalu mengirim token tersebut ke backend (disimpan di Firestore atau hardcoded config, sesuai pilihan arsitektur) supaya backend tahu ke device mana push harus dikirim.

**FR2 — Webhook Telegram**
Backend punya 1 endpoint HTTP yang didaftarkan sebagai webhook Telegram (`setWebhook`). Saat endpoint menerima update:
- Cek `message.chat.id` == `AUTHORIZED_CHAT_ID` (environment variable, bukan hardcoded di kode)
- Cek `message.text` mengandung trigger keyword (misal `/lokasi`)
- Kalau cocok → kirim FCM data message ke device token yang tersimpan
- Kalau tidak cocok (chat_id lain / keyword lain) → abaikan, balas HTTP 200 OK kosong (jangan balas apa-apa ke pengirim yang tidak authorized)

**FR3 — Terima push & ambil lokasi**
`FirebaseMessagingService.onMessageReceived()` menerima data message dengan key misal `"action": "get_location"`. App men-start foreground service bertipe location, lalu memanggil `FusedLocationProviderClient.getCurrentLocation()` dengan `Priority.PRIORITY_HIGH_ACCURACY` dan timeout (misal 25 detik). Fallback ke `Priority.PRIORITY_BALANCED_POWER_ACCURACY` kalau request pertama timeout.

**FR4 — Kirim hasil ke Telegram**
Setelah lokasi didapat (atau gagal), app langsung HTTP POST ke `https://api.telegram.org/bot<TOKEN>/sendMessage` dengan body berisi link `https://maps.google.com/?q=<lat>,<lon>` beserta akurasi (meter). Kalau gagal total, kirim pesan error yang jelas (misal "GPS tidak tersedia, coba lagi di area terbuka").

**FR5 — Stop foreground service**
Setelah pesan terkirim (sukses/gagal), foreground service berhenti dan notifikasi hilang — tidak ada notifikasi permanen yang nongkrong di status bar saat idle (hanya muncul sebentar saat proses berlangsung).

**FR6 — Onboarding flow (one-time)**
Saat app pertama dibuka, tampilkan 1 layar sederhana dengan tombol "Setup" yang memandu user lewat urutan permission request (lihat section 7), lalu layar final "Setup selesai, kamu bisa tutup app ini." App tidak perlu dibuka lagi setelahnya.

---

## 6. NON-FUNCTIONAL REQUIREMENTS

- **Latency**: target end-to-end <10 detik dari pesan Telegram terkirim sampai balasan diterima, dalam kondisi normal (device idle, sinyal baik). Catat di kode kalau ada kondisi yang bisa bikin ini lebih lambat (Doze mode, GPS cold start di dalam ruangan).
- **Battery**: saat idle (tidak ada trigger), app TIDAK boleh melakukan polling/wake lock apapun. Hanya aktif saat menerima push.
- **Security**:
  - `AUTHORIZED_CHAT_ID` dan Telegram bot token **TIDAK boleh di-hardcode** di source code yang di-commit — gunakan `local.properties`/environment variable/Firebase Remote Config/Firestore, sesuai konvensi masing-masing platform
  - Webhook endpoint backend harus validasi **Telegram secret token** (`X-Telegram-Bot-Api-Secret-Token` header, di-set saat `setWebhook`) untuk mencegah orang lain memanggil endpoint tersebut langsung
  - Firebase service account credentials (untuk Admin SDK) disimpan sebagai secret di backend, tidak pernah ada di client/APK
- **Reliability**: kalau FCM push gagal terkirim (device offline), tidak perlu retry otomatis kompleks — cukup biarkan gagal, saya akan kirim ulang `/lokasi` manual.

---

## 7. PERMISSION & ONBOARDING FLOW (one-time, 3-4 tap)

Urutan yang **wajib** mengikuti kebijakan Android (tidak bisa digabung/dilewati):

1. Install APK → toggle "Izinkan dari sumber ini" (sistem, saat instalasi APK non-Play Store)
2. Buka app pertama kali → tombol "Setup" → dialog sistem **"Allow location while using the app"** (foreground location)
3. Dialog sistem terpisah **"Allow all the time"** untuk background location (Android 10+, wajib step terpisah, tidak bisa di skip/gabung — ini kebijakan Google)
4. (Opsional tapi disarankan, terutama HP Xiaomi/Oppo/Vivo) arahkan user ke halaman battery optimization settings untuk whitelist app ini — app bisa pakai `Intent.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` untuk trigger dialog ini langsung dari dalam app, tidak perlu user cari sendiri ke Settings

Setelah 4 langkah ini, app tidak perlu interaksi apapun lagi — baik dibuka, dilihat, atau disentuh user.

---

## 8. DATA MODEL (kalau pakai Firestore)

```
collection: devices
  document: {deviceId atau auto-id}
    - fcm_token: string
    - updated_at: timestamp

collection: config
  document: telegram
    - authorized_chat_id: string
    - bot_token: string (idealnya di Secret Manager, bukan Firestore, kalau bisa)
```

---

## 9. API CONTRACTS

### Telegram webhook payload (contoh, masuk ke backend)
```json
{
  "update_id": 123456,
  "message": {
    "message_id": 1,
    "chat": { "id": 987654321 },
    "text": "/lokasi"
  }
}
```

### FCM data message (dikirim backend ke device)
```json
{
  "message": {
    "token": "<fcm_device_token>",
    "data": { "action": "get_location" },
    "android": { "priority": "high" }
  }
}
```

### Telegram sendMessage (dikirim langsung dari Android app)
```
POST https://api.telegram.org/bot<TOKEN>/sendMessage
Content-Type: application/x-www-form-urlencoded

chat_id=<AUTHORIZED_CHAT_ID>&text=📍 Lokasi: https://maps.google.com/?q=<lat>,<lon> (akurasi ~<acc>m)
```

---

## 10. EDGE CASES & ERROR HANDLING

| Kondisi | Perilaku yang diharapkan |
|---|---|
| GPS tidak dapat fix dalam 25 detik | Fallback ke network-based location; kalau tetap gagal, kirim pesan "Lokasi tidak bisa diambil saat ini" ke Telegram |
| Device offline total (no internet) | FCM tidak akan terkirim; tidak ada yang bisa dilakukan app (tidak perlu ditangani khusus, ini expected limitation) |
| User belum approve background location | App deteksi saat onMessageReceived, kirim pesan ke Telegram: "Izin lokasi background belum aktif, buka app untuk re-setup" |
| Pesan dari chat_id tidak authorized masuk ke webhook | Backend diam-diam abaikan, tidak forward ke device, tidak balas apapun ke pengirim |
| FCM token berubah (reinstall/app data cleared) | App harus re-register token baru ke backend saat `onNewToken()` dipanggil |

---

## 11. PROJECT STRUCTURE YANG DIHARAPKAN

```
android-app/
  app/
    src/main/kotlin/.../
      MainActivity.kt          # onboarding/setup screen
      LocationFcmService.kt    # extends FirebaseMessagingService
      LocationForegroundService.kt
      TelegramSender.kt        # helper kirim HTTP ke Telegram API
    src/main/AndroidManifest.xml
    build.gradle.kts
  google-services.json         # (placeholder, saya isi sendiri dari Firebase console)

backend/
  (struktur sesuai pilihan A: Firebase Functions / pilihan B: Next.js API route)
  README.md                    # instruksi deploy
```

---

## 12. ACCEPTANCE CRITERIA

- [ ] Kirim `/lokasi` dari Telegram → menerima balasan link Google Maps dalam <10 detik (kondisi normal)
- [ ] Pesan dari chat_id lain ke bot tidak memicu apapun di device
- [ ] Setelah 4 langkah setup awal, app tidak perlu dibuka/disentuh lagi untuk trigger berikutnya
- [ ] Tidak ada notifikasi permanen saat app idle (notifikasi hanya muncul sesaat saat proses ambil lokasi)
- [ ] Restart HP → app tetap bisa menerima push (tidak perlu dibuka manual setelah reboot)
- [ ] Source code tidak memuat bot token/chat_id hardcoded di file yang akan di-commit ke version control

---

## 13. PERTANYAAN YANG HARUS DITANYAKAN GEMINI SEBELUM MULAI CODING

1. Pilih backend: Firebase Cloud Functions atau Next.js API route (lihat section 3)?
2. Apakah saya sudah punya Firebase project, atau perlu instruksi bikin dari nol?
3. Apakah saya ingin trigger keyword lebih dari satu (misal `/lokasi` dan `/loc`)?
4. Target Android minimum berapa — apakah HP saya Android 8 ke atas? (perlu saya cek versi Android HP saya)

---

*Dokumen ini dibuat sebagai spesifikasi desain. Belum pernah di-build & di-test end-to-end secara langsung — Gemini & saya perlu validasi perilaku aktual (terutama delay FCM di Doze mode dan compatibility battery optimization per-merk HP) saat implementasi nyata.*
