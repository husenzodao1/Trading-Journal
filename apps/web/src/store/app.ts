'use client';
/** Ҳолати глобалии барнома (zustand) */
import { create } from 'zustand';
import { FEATURED_BY_SYMBOL, zonedParts, type Instrument, type Timeframe } from '@tj/shared';
import { api } from '@/lib/client/api';

export interface Trade {
  id: string; user_id: string; broker_ticket: string | null; source: string; pair: string; direction: 'BUY' | 'SELL'; timeframe: Timeframe;
  entry_price: number; exit_price: number | null; sl: number | null; tp: number | null; lot: number; leverage: number; margin: number;
  commission: number; swap: number; pnl: number; rr: number; status: 'OPEN' | 'CLOSED'; opened_at: string; closed_at: string | null;
  session: 'Asia' | 'London' | 'NewYork'; note: string; mood: string | null; tags: string[];
  discipline_rules: Array<{ label: string; checked: boolean }>; discipline_score: number; screenshot_paths: string[];
  is_locked: boolean; locked_at: string | null; created_at: string; updated_at: string;
}
export interface Profile { id: string; manual_balance: number; daily_loss_limit_pct: number; default_leverage: number; default_pair: string; pinned_symbols: string[]; timezone: string; has_sync_key?: boolean }
export interface Taxonomy { id: string; type: 'tag' | 'mood' | 'rule'; label: string; sort_order: number }
export interface Offloaded { trade_id: string; pair: string; direction: 'BUY' | 'SELL'; pnl: number; rr: number; opened_at: string; session: string | null; mood: string | null; tags: string[]; discipline_score: number; device_label: string | null }

export type View = 'journal' | 'dashboard' | 'calendar' | 'ai';

interface State {
  userId: string | null;
  loaded: boolean;
  profile: Profile | null;
  trades: Trade[];
  taxonomies: Taxonomy[];
  offloaded: Offloaded[];
  instruments: Record<string, Instrument>;
  recentSymbols: string[];
  activePair: string;
  selectedTradeId: string | null;
  timeframe: Timeframe;
  view: View;
  prevMainView: Exclude<View, 'ai'>;
  // UI
  drawerOpen: boolean;          // мобилӣ
  desktopDrawer: boolean;       // ≥ 1024px
  aiDrawerOpen: boolean;
  newTradeOpen: boolean;
  settingsOpen: boolean;
  lightbox: string | null;
  chartFullscreen: boolean;
  similarityOpen: boolean;
  popover: string | null;       // id-и popover-и кушода
  toast: { id: number; msg: string; tone: 'ok' | 'err' } | null;

  set: (p: Partial<State>) => void;
  bootstrap: () => Promise<void>;
  showToast: (msg: string, tone?: 'ok' | 'err') => void;
  setActivePair: (symbol: string, inst?: Instrument) => void;
  selectTrade: (id: string | null) => void;
  upsertTrade: (t: Trade) => void;
  removeTrade: (id: string) => void;
  setView: (v: View) => void;
  instrument: (symbol: string) => Instrument | undefined;
}

const RECENT_KEY = 'tj-recent-symbols';

export const useApp = create<State>((set, get) => ({
  userId: null, loaded: false, profile: null, trades: [], taxonomies: [], offloaded: [],
  instruments: Object.fromEntries([...FEATURED_BY_SYMBOL.entries()]),
  recentSymbols: [], activePair: 'XAUUSD', selectedTradeId: null, timeframe: 'M15', view: 'journal', prevMainView: 'journal',
  drawerOpen: false, desktopDrawer: true, aiDrawerOpen: false, newTradeOpen: false, settingsOpen: false, lightbox: null,
  chartFullscreen: false, similarityOpen: false, popover: null, toast: null,

  set: (p) => set(p),

  bootstrap: async () => {
    const r = await api<{ profile: Profile; trades: Trade[]; taxonomies: Taxonomy[]; offloaded: Offloaded[] }>('/api/bootstrap');
    let recent: string[] = [];
    try { recent = JSON.parse(localStorage.getItem(RECENT_KEY) ?? '[]'); } catch { /* */ }
    const pair = r.profile?.default_pair ?? 'XAUUSD';
    set({ userId: r.profile?.id ?? null, profile: r.profile, trades: r.trades, taxonomies: r.taxonomies, offloaded: r.offloaded, recentSymbols: recent, loaded: true });
    // Асбобҳои савдошуда, ки дар пешфарзҳо нестанд
    const unknown = [...new Set(r.trades.map((t) => t.pair))].filter((s) => !get().instruments[s]);
    if (unknown.length) {
      const found = await Promise.all(unknown.map((s) => api<{ items: Instrument[] }>(`/api/market/search?q=${encodeURIComponent(s)}`).then((x) => x.items.find((i) => i.symbol === s)).catch(() => undefined)));
      set({ instruments: { ...get().instruments, ...Object.fromEntries(found.filter(Boolean).map((i) => [i!.symbol, i!])) } });
    }
    get().setActivePair(pair);
  },

  showToast: (msg, tone = 'ok') => set({ toast: { id: Date.now(), msg, tone } }),

  setActivePair: (symbol, inst) => {
    const s = symbol.toUpperCase();
    const recent = [s, ...get().recentSymbols.filter((x) => x !== s)].slice(0, 8);
    try { localStorage.setItem(RECENT_KEY, JSON.stringify(recent)); } catch { /* */ }
    const list = get().trades.filter((t) => t.pair === s);
    set({
      activePair: s, recentSymbols: recent, selectedTradeId: list[0]?.id ?? null, similarityOpen: false,
      instruments: inst ? { ...get().instruments, [s]: inst } : get().instruments,
      timeframe: list[0]?.timeframe ?? get().timeframe,
    });
  },

  selectTrade: (id) => {
    const t = get().trades.find((x) => x.id === id);
    set({ selectedTradeId: id, similarityOpen: false, ...(t ? { timeframe: t.timeframe } : {}), ...(typeof window !== 'undefined' && window.innerWidth < 1024 ? { drawerOpen: false } : {}) });
  },

  upsertTrade: (t) => {
    const others = get().trades.filter((x) => x.id !== t.id);
    set({ trades: [t, ...others].sort((a, b) => b.opened_at.localeCompare(a.opened_at)) });
  },
  removeTrade: (id) => set({ trades: get().trades.filter((x) => x.id !== id) }),

  setView: (v) => {
    const cur = get().view;
    set({ view: v, prevMainView: v !== 'ai' ? v : cur !== 'ai' ? cur : get().prevMainView, popover: null });
  },

  instrument: (symbol) => get().instruments[symbol.toUpperCase()],
}));

/** Санаи имрӯза дар минтақаи вақти корбар */
export const todayIso = (tz?: string) => zonedParts(new Date(), tz ?? 'Asia/Dushanbe').iso;
export const tradeDayIso = (t: Pick<Trade, 'opened_at'>, tz?: string) => zonedParts(t.opened_at, tz ?? 'Asia/Dushanbe').iso;
/** Савдо танҳо дар рӯзи худ ва то қулф таҳрир мешавад (база ҳам инро кафолат медиҳад) */
export const isEditable = (t: Trade, tz?: string) => !t.is_locked && tradeDayIso(t, tz) === todayIso(tz);
