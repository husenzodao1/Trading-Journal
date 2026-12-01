'use client';
/** Popover-и «Монандӣ»: топ-5 сетап бо спарклайн, PnL, R:R, ҳолат ва тегҳо */
import { t } from '@/lib/i18n';
import { useEffect, useState } from 'react';
import { ScanSearch, X, Loader2 } from 'lucide-react';
import { fmtDateShort, fmtMoney, type Candle, type Timeframe } from '@tj/shared';
import { useApp, type Trade } from '@/store/app';
import { api } from '@/lib/client/api';

export interface SimItem { id: string; pair: string; direction: 'BUY' | 'SELL'; score: number; pnl: number; rr: number; mood?: string | null; tags: string[]; session?: string; note: string; opened_at: string; sparkline: Candle[] }

export function Sparkline({ candles, win, w = 64, h = 26 }: { candles: Candle[]; win: boolean; w?: number; h?: number }) {
  if (candles.length < 2) return <svg width={w} height={h} />;
  const closes = candles.map((c) => c.close);
  const min = Math.min(...closes), max = Math.max(...closes), r = max - min || 1;
  const pts = closes.map((c, i) => `${((i / (closes.length - 1)) * w).toFixed(1)},${(h - 2 - ((c - min) / r) * (h - 4)).toFixed(1)}`).join(' ');
  return <svg width={w} height={h} className="shrink-0" aria-hidden><polyline points={pts} fill="none" stroke={win ? '#3ECF8E' : '#E05A5A'} strokeWidth="1.25" strokeLinejoin="round" /></svg>;
}

export function SimilarityList({ items, onPick, tz }: { items: SimItem[]; onPick: (id: string) => void; tz?: string }) {
  return (
    <div className="divide-y divide-hairline">
      {items.map((m) => (
        <button key={m.id} type="button" onClick={() => onPick(m.id)} className="flex w-full items-center gap-3 px-3.5 py-2.5 text-left transition-colors hover:bg-elevated">
          <Sparkline candles={m.sparkline} win={m.pnl >= 0} />
          <div className="min-w-0 flex-1">
            <div className="flex items-center justify-between gap-2">
              <span className="num font-mono text-[11px]"><span className={m.direction === 'BUY' ? 'text-emerald' : 'text-danger'}>{m.direction}</span> <span className="text-txt-secondary">{fmtDateShort(m.opened_at, tz)}</span></span>
              <span className="num font-mono text-[11px] font-semibold text-emerald">{m.score}%</span>
            </div>
            <div className="mt-0.5 flex items-center justify-between gap-2">
              <span className="truncate text-[10px] text-txt-muted">{[m.mood, ...m.tags.slice(0, 2)].filter(Boolean).join('  ')}</span>
              <span className={`num shrink-0 font-mono text-[10px] ${m.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(m.pnl, true)}  {m.rr >= 0 ? '+' : ''}{m.rr.toFixed(1)}R</span>
            </div>
          </div>
        </button>
      ))}
    </div>
  );
}

export function SimilarityPopover({ trade, timeframe }: { trade: Trade; timeframe: Timeframe }) {
  const { set, selectTrade, trades, profile } = useApp();
  const [items, setItems] = useState<SimItem[] | null>(null);
  const [err, setErr] = useState<string | null>(null);
  useEffect(() => {
    setItems(null); setErr(null);
    api<{ items: SimItem[] }>(`/api/similarity?trade_id=${trade.id}&tf=${timeframe}`).then((r) => setItems(r.items)).catch((e) => setErr(e.message));
  }, [trade.id, timeframe]);
  return (
    <div className="animate-pop absolute right-2.5 top-10 z-30 flex max-h-[82%] w-[275px] flex-col overflow-hidden rounded-card border border-hairline bg-surface sm:w-[320px]" data-no-drawer-swipe>
      <div className="flex shrink-0 items-center justify-between border-b border-hairline px-3.5 py-2">
        <div className="flex items-center gap-2"><ScanSearch className="h-3.5 w-3.5 text-emerald" strokeWidth={1.75} /><span className="text-xs font-semibold text-txt-primary">{t("Монандӣ")}</span></div>
        <button type="button" onClick={() => set({ similarityOpen: false })} aria-label={t("Пӯшидан")} className="p-0.5 text-txt-secondary hover:text-txt-primary"><X className="h-3.5 w-3.5" strokeWidth={1.5} /></button>
      </div>
      <div className="overflow-y-auto">
        {!items && !err && <div className="flex justify-center py-6"><Loader2 className="h-4 w-4 animate-spin text-txt-muted" /></div>}
        {err && <p className="px-4 py-6 text-center text-xs text-txt-muted">{err}</p>}
        {items && !items.length && <p className="px-4 py-6 text-center text-xs text-txt-muted">{t("Ҳанӯз савдоҳои монанд нест")}</p>}
        {items && items.length > 0 && <SimilarityList items={items} tz={profile?.timezone} onPick={(id) => { if (trades.some((t) => t.id === id)) selectTrade(id); set({ similarityOpen: false }); }} />}
      </div>
    </div>
  );
}
