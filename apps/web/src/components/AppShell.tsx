'use client';
/** Пӯсти барнома: санҷиши сессия → боркунӣ → экранҳо, drawer, модалҳо, навигатсия */
import { useEffect, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { useApp } from '@/store/app';
import { sb } from '@/lib/client/supabase';
import { track, flush } from '@/lib/client/telemetry';
import { useBackStack } from '@/hooks/useBackStack';
import { useIsDesktop } from '@/hooks/useMediaQuery';
import { AuthScreen } from './AuthScreen';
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
  const [auth, setAuth] = useState<'loading' | 'out' | 'in'>('loading');
  const [err, setErr] = useState<string | null>(null);
  const { loaded, view, bootstrap, set } = useApp();
  const desktop = useIsDesktop();
  useBackStack();

  useEffect(() => {
    const client = sb();
    let current: string | null = null;
    const handle = async (uid: string | null) => {
      if (uid === current) return;
      current = uid;
      if (!uid) { setAuth('out'); return; }
      setAuth('in');
      try { await bootstrap(uid); track('app_open', { metadata: { w: window.innerWidth } }); }
      catch (e) { setErr((e as Error).message); }
    };
    client.auth.getSession().then(({ data }) => handle(data.session?.user.id ?? null));
    const { data: sub } = client.auth.onAuthStateChange((_e, session) => { void handle(session?.user.id ?? null); });
    return () => { sub.subscription.unsubscribe(); void flush(true); };
  }, [bootstrap]);

  useEffect(() => { if (desktop) set({ drawerOpen: false }); }, [desktop, set]);

  if (auth === 'loading' || (auth === 'in' && !loaded && !err)) {
    return <div className="flex h-[100dvh] items-center justify-center bg-canvas"><Loader2 className="h-5 w-5 animate-spin text-txt-muted" /></div>;
  }
  if (auth === 'out') return <AuthScreen />;
  if (err) {
    return (
      <div className="flex h-[100dvh] flex-col items-center justify-center gap-3 bg-canvas p-6 text-center">
        <p className="text-sm text-txt-primary">Маълумот бор нашуд</p>
        <p className="text-xs text-txt-secondary">{err}</p>
        <button type="button" onClick={() => location.reload()} className="rounded-ctl border border-hairline px-4 py-2 text-xs text-emerald hover:border-emerald">Аз нав</button>
      </div>
    );
  }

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
