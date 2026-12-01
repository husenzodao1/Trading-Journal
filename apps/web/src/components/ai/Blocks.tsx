'use client';
/** 5 блоки Generative UI: stats_grid, inline_chart, trade_day_card, risk_card, similarity_cards */
import { t as tr } from '@/lib/i18n';
import { useEffect, useState } from 'react';
import { ShieldAlert, ExternalLink, ScanSearch } from 'lucide-react';
import { fmtMoney, fmtPrice, TF_SECONDS, isTimeframe, type UIBlock, type Candle } from '@tj/shared';
import { useApp } from '@/store/app';
import { api } from '@/lib/client/api';
import { TradeChart } from '../journal/TradeChart';
import { SimilarityList } from '../journal/SimilarityPopover';

const toneCls = (t?: string) => (t === 'pos' ? 'text-emerald' : t === 'neg' ? 'text-danger' : 'text-txt-primary');

function useOpenTrade() {
  const { trades, setView, selectTrade, setActivePair, showToast } = useApp();
  return (id: string) => {
    const t = trades.find((x) => x.id === id);
    if (!t) { showToast(tr("Савдо дар архиви телефон аст"), 'err'); return; }
    setActivePair(t.pair); selectTrade(id); setView('journal');
  };
}

export function Block({ b }: { b: UIBlock }) {
  switch (b.type) {
    case 'stats_grid': return (
      <div className="rounded-card border border-hairline bg-surface p-3">
        {b.title && <span className="mb-2 block font-mono text-[10px] text-txt-muted">{b.title}</span>}
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
          {b.items.map((it) => (
            <div key={it.label} className="rounded-ctl border border-hairline bg-canvas p-2.5">
              <span className="block text-[10px] text-txt-secondary">{it.label}</span>
              <span className={`num mt-0.5 block font-mono text-sm font-semibold ${toneCls(it.tone)}`}>{it.value}</span>
            </div>
          ))}
        </div>
      </div>
    );
    case 'inline_chart': return <InlineChart b={b} />;
    case 'trade_day_card': return <DayCard b={b} />;
    case 'risk_card': {
      const c = b.level === 'high' ? 'text-danger border-danger/40' : b.level === 'medium' ? 'text-amber border-amber/40' : 'text-emerald border-emerald/40';
      const lbl = b.level === 'high' ? tr("Баланд") : b.level === 'medium' ? tr("Миёна") : tr("Паст");
      return (
        <div className="rounded-card border border-hairline bg-surface p-3.5">
          <div className="mb-2.5 flex items-center justify-between">
            <div className="flex items-center gap-2"><ShieldAlert className={`h-4 w-4 ${c.split(' ')[0]}`} strokeWidth={1.5} /><span className="text-xs font-semibold text-txt-primary">{b.title}</span></div>
            <span className={`num rounded-pill border px-2 py-0.5 font-mono text-[11px] ${c}`}>{lbl} {b.score}</span>
          </div>
          <div className="mb-2.5 h-[2px] w-full overflow-hidden rounded-full bg-canvas"><div className={`h-full ${b.level === 'high' ? 'bg-danger' : b.level === 'medium' ? 'bg-amber' : 'bg-emerald'}`} style={{ width: `${b.score}%` }} /></div>
          <ul className="flex flex-col gap-1.5 text-xs text-txt-secondary">{b.reasons.map((r) => <li key={r} className="flex gap-2"><span className="mt-1.5 h-1 w-1 shrink-0 rounded-full bg-txt-muted" />{r}</li>)}</ul>
          <p className="mt-3 border-t border-hairline pt-2.5 text-xs text-txt-primary">{b.suggestion}</p>
        </div>
      );
    }
    case 'similarity_cards': return <SimCards b={b} />;
    default: return null;
  }
}

function InlineChart({ b }: { b: Extract<UIBlock, { type: 'inline_chart' }> }) {
  const open = useOpenTrade();
  const [candles, setCandles] = useState<Candle[]>(b.candles ?? []);
  useEffect(() => {
    if (b.candles?.length) return;
    // Шамъҳо ҳангоми ҳифзи ҷой тоза шудаанд → аз нав бор мекунем
    const tf = isTimeframe(b.timeframe) ? b.timeframe : 'M15';
    const sec = TF_SECONDS[tf];
    const from = b.trade.opened_at - 36 * sec, to = (b.trade.closed_at ?? b.trade.opened_at) + 14 * sec;
    api<{ candles: Candle[] }>(`/api/market/candles?symbol=${b.symbol}&tf=${tf}&from=${from}&to=${to}`).then((r) => setCandles(r.candles)).catch(() => {});
  }, [b]);
  const t = b.trade, win = t.pnl >= 0;
  return (
    <div className="overflow-hidden rounded-card border border-hairline bg-surface">
      <div className="flex items-center justify-between border-b border-hairline px-3 py-2">
        <div className="num flex items-center gap-2 font-mono text-[11px]">
          <span className="font-semibold text-txt-primary">{b.symbol}</span>
          <span className={t.direction === 'BUY' ? 'text-emerald' : 'text-danger'}>{t.direction}</span>
          <span className="text-txt-muted">{b.timeframe}</span>
          <span className="text-txt-secondary">{fmtPrice(t.entry, b.decimals)} → {fmtPrice(t.exit, b.decimals)}</span>
        </div>
        <span className={`num font-mono text-[11px] font-semibold ${win ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(t.pnl, true)}</span>
      </div>
      <div className="h-[180px] w-full">
        {candles.length > 0 && <TradeChart compact candles={candles} decimals={b.decimals} showLevels trade={{ direction: t.direction, entry: t.entry, exit: t.exit, sl: t.sl, tp: t.tp, pnl: t.pnl, openedAt: t.opened_at, closedAt: t.closed_at }} onTap={() => open(t.id)} fitKey={t.id} />}
      </div>
      <button type="button" onClick={() => open(t.id)} className="flex w-full items-center justify-center gap-1.5 border-t border-hairline py-2 text-[11px] text-txt-secondary transition-colors hover:text-emerald">
        <ExternalLink className="h-3 w-3" strokeWidth={1.5} /><span>{tr("Кушодани савдо")}</span>
      </button>
    </div>
  );
}

function DayCard({ b }: { b: Extract<UIBlock, { type: 'trade_day_card' }> }) {
  const open = useOpenTrade();
  return (
    <div className="rounded-card border border-hairline bg-surface p-3">
      <div className="mb-2 flex items-center justify-between border-b border-hairline pb-2">
        <span className="num font-mono text-xs font-semibold text-txt-primary">{b.date}</span>
        <span className="num font-mono text-xs"><span className="text-txt-muted">{b.count}  </span><span className={b.pnl >= 0 ? 'text-emerald' : 'text-danger'}>{fmtMoney(b.pnl, true)}</span></span>
      </div>
      <div className="flex flex-col gap-1.5">
        {b.trades.length ? b.trades.map((t) => (
          <button key={t.id} type="button" onClick={() => open(t.id)} className="flex items-center justify-between rounded-ctl border border-hairline bg-canvas px-2.5 py-2 text-left transition-colors hover:border-active">
            <span className="num flex items-center gap-2 font-mono text-[11px]"><span className="text-txt-primary">{t.pair}</span><span className={t.direction === 'BUY' ? 'text-emerald' : 'text-danger'}>{t.direction}</span><span className="text-txt-secondary">{t.time}</span><span className="font-sans text-txt-muted">{t.mood ?? ''}</span></span>
            <span className={`num font-mono text-[11px] font-semibold ${t.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(t.pnl, true)}</span>
          </button>
        )) : <span className="py-2 text-center text-xs text-txt-muted">{tr("Дар ин рӯз савдо нест")}</span>}
      </div>
    </div>
  );
}

function SimCards({ b }: { b: Extract<UIBlock, { type: 'similarity_cards' }> }) {
  const open = useOpenTrade();
  const tz = useApp((s) => s.profile?.timezone);
  return (
    <div className="overflow-hidden rounded-card border border-hairline bg-surface">
      <div className="flex items-center gap-2 border-b border-hairline px-3.5 py-2"><ScanSearch className="h-3.5 w-3.5 text-emerald" strokeWidth={1.75} /><span className="text-xs font-semibold text-txt-primary">{tr("Сетапҳои монанд")}</span></div>
      <SimilarityList items={b.items} onPick={open} tz={tz} />
    </div>
  );
}
