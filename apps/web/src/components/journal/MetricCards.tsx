'use client';
/** 8 карти алоҳида (4×2): Даромад, Баромад, SL, TP, Ҳаҷм, Плечо, R:R, PnL */
import { t as tr } from '@/lib/i18n';
import { fmtMoney } from '@tj/shared';
import type { Trade } from '@/store/app';
import { CountUp } from '../ui/misc';

function Card({ label, value, cls = 'text-txt-primary', tap, big = false, onToggleLevels }: { label: string; value: React.ReactNode; cls?: string; tap?: boolean; big?: boolean; onToggleLevels?: () => void }) {
  const inner = (<><span className="block font-sans text-[10px] text-txt-secondary">{label}</span><span className={`mt-0.5 block truncate font-medium ${big ? 'text-[13px] font-semibold leading-tight sm:text-[15px]' : 'text-[11px] sm:text-xs'} ${cls}`}>{value}</span></>);
  return tap
    ? <button type="button" onClick={onToggleLevels} className="min-w-0 rounded-ctl border border-hairline bg-surface p-2.5 text-left transition-colors hover:border-active">{inner}</button>
    : <div className="min-w-0 rounded-ctl border border-hairline bg-surface p-2.5">{inner}</div>;
}

function P({ v, decimals }: { v: number | null; decimals: number }) {
  return v == null ? <>—</> : <CountUp value={v} format={(x) => x.toFixed(decimals)} duration={740} />;
}

export function MetricCards({ t, decimals, onToggleLevels, livePnl }: { t: Trade; decimals: number; onToggleLevels: () => void; livePnl?: number | null }) {
  // Савдои кушода: PnL-и зинда аз нархи охирин
  const pnl = t.status === 'OPEN' && livePnl != null ? livePnl : t.pnl;
  const win = pnl >= 0;
  return (
    <div id="trade-metrics" className="grid shrink-0 grid-cols-4 gap-2 px-3 py-3 font-mono text-[11px] sm:px-4">
      <Card tap onToggleLevels={onToggleLevels} label={tr("Даромад")} value={<P decimals={decimals} v={t.entry_price} />} />
      <Card tap onToggleLevels={onToggleLevels} label={tr("Баромад")} value={<P decimals={decimals} v={t.exit_price} />} />
      <Card tap onToggleLevels={onToggleLevels} label="Stop-Loss" value={<P decimals={decimals} v={t.sl} />} cls="text-danger" />
      <Card tap onToggleLevels={onToggleLevels} label="Take-Profit" value={<P decimals={decimals} v={t.tp} />} cls="text-emerald" />
      <Card label={tr("Ҳаҷм")} value={<CountUp value={t.lot} format={(x) => x.toFixed(2)} duration={680} />} cls="text-txt-secondary" />
      <Card label={tr("Плечо")} value={<CountUp value={t.leverage} format={(x) => `1:${Math.round(x)}`} duration={680} />} cls="text-txt-secondary" />
      <Card big label="R:R" value={<CountUp value={t.rr} format={(x) => `${x >= 0 ? '+' : ''}${x.toFixed(1)}R`} duration={840} />} cls={win ? 'text-emerald' : 'text-danger'} />
      <Card big label={t.status === 'OPEN' ? 'PnL · LIVE' : 'PnL'} value={<CountUp value={pnl} format={(x) => fmtMoney(x, true)} duration={880} />} cls={win ? 'text-emerald' : 'text-danger'} />
    </div>
  );
}
