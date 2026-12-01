/**
 * Layout-и асосӣ. Ҳуруф:
 *  - Inter — ҳуруфи дақиқ ва минималии интерфейс (кириллии пурра + ҳарфҳои тоҷикӣ ҳ ҷ ӣ ӯ қ ғ);
 *  - JetBrains Mono — ҳамаи рақамҳо (нарх, PnL, сана) бо tabular-nums.
 * Эзоҳ: Plus Jakarta Sans дар Google Fonts ҳарфҳои асосии кириллиро надорад, бинобар ин Inter интихоб шуд.
 */
import type { Metadata, Viewport } from 'next';
// Ҳуруфҳо худ-хост мешаванд (бе вобастагӣ ба Google Fonts ҳангоми сохтан)
import '@fontsource-variable/inter/wght.css';
import '@fontsource-variable/jetbrains-mono/wght.css';
import './globals.css';

export const metadata: Metadata = {
  title: 'Журнали савдо',
  description: 'Журнали савдо ва таҳлилгари AI',
  robots: { index: false, follow: false },
};

export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1,
  maximumScale: 1,
  userScalable: false,
  themeColor: '#0D0F13',
  viewportFit: 'cover',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="tg">
      <body className="bg-canvas text-txt-primary font-sans antialiased">{children}</body>
    </html>
  );
}
