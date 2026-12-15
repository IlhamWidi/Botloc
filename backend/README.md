# Botloc Backend (Next.js API Route)

Backend relay untuk menerima webhook dari Telegram (`/lokasi` atau `/loc`), memvalidasi `AUTHORIZED_CHAT_ID` & `X-Telegram-Bot-Api-Secret-Token`, lalu mengirim high-priority FCM data message ke HP Android via Firebase Admin SDK.

## 1. Isi Environment Variables

Salin `.env.example` menjadi `.env.local` (file `.env.local` kosong sudah dibuatkan, tinggal diisi):

```bash
cp .env.example .env.local
```

Daftar variabel yang wajib diisi:

| Variabel | Sumber |
|---|---|
| `TELEGRAM_BOT_TOKEN` | Token bot dari `@BotFather` di Telegram |
| `AUTHORIZED_CHAT_ID` | Chat ID Telegram kamu (cek lewat `@userinfobot`) |
| `TELEGRAM_WEBHOOK_SECRET` | String acak buatanmu sendiri (misal 32+ karakter alfanumerik) |
| `APP_API_SECRET` | String acak buatanmu sendiri (**harus sama** dengan `APP_API_SECRET` di `android-app/local.properties`) |
| `FIREBASE_PROJECT_ID` | `project_id` dari Firebase Service Account JSON |
| `FIREBASE_CLIENT_EMAIL` | `client_email` dari Firebase Service Account JSON |
| `FIREBASE_PRIVATE_KEY` | `private_key` dari Firebase Service Account JSON (pertahankan `\n` dalam 1 baris, diapit `"..."`) |

Cara mendapatkan 3 kredensial Firebase di atas:
1. Buka [Firebase Console](https://console.firebase.google.com/) -> pilih project kamu.
2. Klik ikon gir (**Project Settings**) -> tab **Service accounts**.
3. Klik **Generate new private key** -> download file JSON.
4. Buka file JSON tersebut dengan Notepad/VS Code, salin `project_id`, `client_email`, dan `private_key`.
5. Pastikan **Firestore Database** sudah diaktifkan di Firebase Console (mode **Production / Locked**, karena hanya backend via Admin SDK yang mengaksesnya).

## 2. Jalankan Lokal (Opsional untuk Test)

```bash
npm install
npm run dev
```

Cek health endpoint: `http://localhost:3000/api/health`

## 3. Deploy ke Vercel (Gratis, Tanpa Blaze Plan)

1. Push repo ke GitHub (atau deploy langsung via `npx vercel` dari folder `backend/`).
2. Di Vercel Dashboard -> **Settings > Environment Variables**, masukkan semua 7 variabel di atas.
3. Deploy! Catat URL production kamu, misal `https://botloc-backend.vercel.app`.

## 4. Daftarkan Webhook Telegram (`setWebhook`)

Setelah backend online, jalankan perintah ini **sekali saja** (ganti `<TELEGRAM_BOT_TOKEN>`, `<BACKEND_URL>`, dan `<TELEGRAM_WEBHOOK_SECRET>`):

PowerShell:
```powershell
Invoke-RestMethod -Method Post -Uri "https://api.telegram.org/bot<TELEGRAM_BOT_TOKEN>/setWebhook" -ContentType "application/json" -Body '{"url":"https://<BACKEND_URL>/api/telegram/webhook","secret_token":"<TELEGRAM_WEBHOOK_SECRET>"}'
```

Atau via `curl`:
```bash
curl -X POST "https://api.telegram.org/bot<TELEGRAM_BOT_TOKEN>/setWebhook" \
  -H "Content-Type: application/json" \
  -d '{"url":"https://<BACKEND_URL>/api/telegram/webhook","secret_token":"<TELEGRAM_WEBHOOK_SECRET>"}'
```

Jika berhasil, Telegram akan membalas `{"ok":true,"result":true,"description":"Webhook was set"}`.
