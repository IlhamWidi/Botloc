import crypto from "crypto";
import { FieldValue } from "firebase-admin/firestore";
import { NextRequest, NextResponse } from "next/server";
import { getDb } from "@/lib/firebase-admin";

function safeEqual(a: string, b: string): boolean {
  const bufA = Buffer.from(a);
  const bufB = Buffer.from(b);
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

export async function POST(request: NextRequest) {
  const expectedSecret = process.env.APP_API_SECRET;
  if (!expectedSecret) {
    console.error("APP_API_SECRET is not configured");
    return NextResponse.json({ error: "Server misconfigured" }, { status: 500 });
  }

  const providedSecret = request.headers.get("x-app-secret") ?? "";
  if (!safeEqual(providedSecret, expectedSecret)) {
    return NextResponse.json({ error: "Unauthorized" }, { status: 401 });
  }

  let body: { token?: unknown; deviceId?: unknown };
  try {
    body = await request.json();
  } catch {
    return NextResponse.json({ error: "Invalid JSON" }, { status: 400 });
  }

  const token = typeof body.token === "string" ? body.token.trim() : "";
  if (!token) {
    return NextResponse.json({ error: "Missing fcm token" }, { status: 400 });
  }

  // Default to "primary" for single-user personal device setup
  const rawDeviceId = typeof body.deviceId === "string" ? body.deviceId.trim() : "primary";
  const deviceId = rawDeviceId.replace(/[^a-zA-Z0-9_-]/g, "") || "primary";

  try {
    const db = getDb();
    await db.collection("devices").doc(deviceId).set(
      {
        fcm_token: token,
        updated_at: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    return NextResponse.json({ ok: true, deviceId });
  } catch (error) {
    console.error("Failed to store FCM token:", error);
    return NextResponse.json({ error: "Database error" }, { status: 500 });
  }
}
