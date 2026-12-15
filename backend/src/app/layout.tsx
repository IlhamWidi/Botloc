import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Botloc Relay",
  description: "On-demand Telegram to FCM location trigger relay",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="id">
      <body>{children}</body>
    </html>
  );
}
