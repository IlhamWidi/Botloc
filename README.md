# Botloc — On-Demand Android Location Tracker (Self-Use)

Tracker lokasi pribadi on-demand via Telegram + FCM Push (tanpa polling background, hemat baterai).

## Struktur Project

- `backend/` — Next.js App Router API (`POST /api/telegram/webhook`, `POST /api/register-token`, `GET /api/health`)
- `android-app/` — Aplikasi Android Kotlin (`minSdk 26`, `targetSdk 36`)

## Urutan Setup Lengkap

### Langkah 1: Siapkan Bot Telegram
1. Chat `@BotFather` di Telegram -> `/newbot` -> catat `TELEGRAM_BOT_TOKEN`.
2. Chat `@userinfobot` di Telegram -> catat `Id` kamu sebagai `AUTHORIZED_CHAT_ID`.
3. Siapkan 2 string acak (misal pakai password generator):
   - `TELEGRAM_WEBHOOK_SECRET`
   - `APP_API_SECRET`

### Langkah 2: Siapkan Firebase Project (yang sudah kamu punya)
1. Buka Firebase Console -> pilih project kamu.
2. **Aktifkan Firestore Database** (bisa pilih mode **Production** / locked, karena hanya Admin SDK di backend yang membaca/menulis).
3. **Untuk Backend**: Project Settings -> **Service accounts** -> **Generate new private key** -> simpan JSON untuk mengisi `FIREBASE_PROJECT_ID`, `FIREBASE_CLIENT_EMAIL`, `FIREBASE_PRIVATE_KEY`.
4. **Untuk Android App**: Project Settings -> **Your apps** -> Add app **Android** dengan package name `com.botloc.tracker` -> download `google-services.json` dan taruh di `android-app/app/google-services.json`.

### Langkah 3: Isi Env & Deploy Backend
1. Isi `backend/.env.local` (lihat panduan di `backend/README.md`).
2. Deploy folder `backend/` ke Vercel (atau server Node.js kamu) dan masukkan 7 env variable tersebut di dashboard Vercel.
3. Jalankan `setWebhook` Telegram (lihat `backend/README.md`).

### Langkah 4: Isi `local.properties` & Build Android APK
1. Salin `android-app/local.properties.example` menjadi `android-app/local.properties` lalu isi:
   - `sdk.dir` (path Android SDK di PC kamu)
   - `TELEGRAM_BOT_TOKEN`
   - `AUTHORIZED_CHAT_ID`
   - `BACKEND_URL` (URL backend Vercel kamu, tanpa `/` di akhir)
   - `APP_API_SECRET` (harus sama dengan di backend)
2. Pastikan `android-app/app/google-services.json` sudah ada.
3. Build APK dari Android Studio atau terminal:
   ```powershell
   cd android-app
   .\gradlew.bat assembleDebug
   ```
   File APK ada di `android-app/app/build/outputs/apk/debug/app-debug.apk`.

### Langkah 5: Install & Onboarding di HP (Sekali Saja)
1. Install `app-debug.apk` di HP Android kamu.
2. Buka app **Botloc** -> tap **Setup** -> ikuti 4 dialog izin:
   - Izinkan Notifikasi
   - Izinkan Lokasi **While using the app**
   - Izinkan Lokasi **Allow all the time** (Background)
   - Izinkan **Ignore Battery Optimization**
3. Jika muncul tulisan **"Setup selesai, kamu bisa tutup app ini."**, tutup app.
4. Uji coba dengan mengirim `/lokasi` atau `/loc` ke bot Telegram kamu!
