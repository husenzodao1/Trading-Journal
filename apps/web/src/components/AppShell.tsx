'use client';
/** Пӯсти барнома (реҷаи як соҳиб — бе воридшавӣ): боркунӣ → экранҳо, drawer, модалҳо, навигатсия */
import { useEffect, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { useApp } from '@/store/app';
import { track, flush } from '@/lib/client/telemetry';
import { useBackStack } from '@/hooks/useBackStack';
import { useIsDesktop } from '@/hooks/useMediaQuery';
import { getLang, t } from '@/lib/i18n';
import { Header } from './Header';
import { BottomNav } from './BottomNav';
import { TradesDrawer } from './TradesDrawer';
import { JournalView } from './journal/JournalView';
import { DashboardView } from './dashboard/DashboardView';
import { CalendarView } from './calendar/CalendarView';
import { AIView } from './ai/AIView';
import { NewTradeModal } from './modals/NewTradeModal';
import { SettingsModal } from './modals/SettingsModal';
import { Toast, Lightbox } from './ui/misc';

export function AppShell() {
  const [err, setErr] = useState<string | null>(null);
  const { loaded, view, bootstrap, set } = useApp();
  const desktop = useIsDesktop();
  useBackStack();

  useEffect(() => {
    document.documentElement.lang = getLang();
    bootstrap().then(() => track('app_open', { metadata: { w: window.innerWidth } })).catch((e) => setErr((e as Error).message));
    return () => { void flush(true); };
  }, [bootstrap]);

  useEffect(() => { if (desktop) set({ drawerOpen: false }); }, [desktop, set]);

  if (err) {
    return (
      <div className="flex h-[100dvh] flex-col items-center justify-center gap-3 bg-canvas p-6 text-center">
        <p className="text-sm text-txt-primary">{t('Маълумот бор нашуд')}</p>
        <p className="text-xs text-txt-secondary">{err}</p>
        <button type="button" onClick={() => location.reload()} className="rounded-ctl border border-hairline px-4 py-2 text-xs text-emerald hover:border-emerald">{t('Аз нав')}</button>
      </div>
    );
  }
  if (!loaded) return <div className="flex h-[100dvh] items-center justify-center bg-canvas"><Loader2 className="h-5 w-5 animate-spin text-txt-muted" /></div>;

  const isAI = view === 'ai';
  return (
    <div className="flex h-[100dvh] flex-col overflow-hidden bg-canvas text-txt-primary">
      {!isAI && <Header />}
      {!isAI && (
        <div className="relative flex min-h-0 flex-1 overflow-hidden pb-14">
          <TradesDrawer />
          {view === 'journal' && <JournalView />}
          {view === 'dashboard' && <DashboardView />}
          {view === 'calendar' && <CalendarView />}
        </div>
      )}
      {isAI && <AIView />}
      {!isAI && <BottomNav />}
      <NewTradeModal />
      <SettingsModal />
      <Lightbox />
      <Toast />
    </div>
  );
}
