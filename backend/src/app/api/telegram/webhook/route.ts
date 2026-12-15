import crypto from "crypto";
import { NextRequest, NextResponse } from "next/server";
import { getDb, getFcm } from "@/lib/firebase-admin";

const TRIGGER_COMMANDS = new Set(["/lokasi", "/loc"]);

interface TelegramUpdate {
  update_id?: number;
  message?: {
    message_id?: number;
    chat?: {
      id?: number | string;
    };
    text?: string;
  };
}

function safeEqual(a: string, b: string): boolean {
  const bufA = Buffer.from(a);
  const bufB = Buffer.from(b);
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function extractCommand(text: string): string {
  const firstWord = text.trim().split(/\s+/)[0] ?? "";
  return firstWord.split("@")[0].toLowerCase();
}

export async function POST(request: NextRequest) {
  const webhookSecret = process.env.TELEGRAM_WEBHOOK_SECRET;
  const authorizedChatId = process.env.AUTHORIZED_CHAT_ID;

  if (!webhookSecret || !authorizedChatId) {
    console.error("TELEGRAM_WEBHOOK_SECRET or AUTHORIZED_CHAT_ID is not configured");
    return new NextResponse(null, { status: 500 });
  }

  // Validate Telegram secret token header (NFR Security)
  const headerSecret = request.headers.get("x-telegram-bot-api-secret-token") ?? "";
  if (!safeEqual(headerSecret, webhookSecret)) {
    return new NextResponse(null, { status: 401 });
  }

  let update: TelegramUpdate;
  try {
    update = await request.json();
  } catch {
    return new NextResponse(null, { status: 200 });
  }

  const chatId = update.message?.chat?.id;
  const text = update.message?.text;

  // Ignore unauthorized chat_id or non-text updates silently with 200 OK
  if (chatId === undefined || String(chatId) !== authorizedChatId.trim() || typeof text !== "string") {
    return new NextResponse(null, { status: 200 });
  }

  const command = extractCommand(text);
  if (!TRIGGER_COMMANDS.has(command)) {
    return new NextResponse(null, { status: 200 });
  }

  try {
    const db = getDb();
    let fcmToken: string | undefined;

    const primaryDoc = await db.collection("devices").doc("primary").get();
    if (primaryDoc.exists) {
      fcmToken = primaryDoc.data()?.fcm_token as string | undefined;
    } else {
      const snapshot = await db
        .collection("devices")
        .orderBy("updated_at", "desc")
        .limit(1)
        .get();
      fcmToken = snapshot.docs[0]?.data()?.fcm_token as string | undefined;
    }

    if (!fcmToken) {
      console.warn("No FCM token registered in Firestore 'devices' collection");
      return new NextResponse(null, { status: 200 });
    }

    await getFcm().send({
      token: fcmToken,
      data: {
        action: "get_location",
      },
      android: {
        priority: "high",
      },
    });
  } catch (error) {
    console.error("Failed to dispatch FCM trigger:", error);
  }

  // Always return 200 OK to Telegram so it does not retry the webhook repeatedly
  return new NextResponse(null, { status: 200 });
}
