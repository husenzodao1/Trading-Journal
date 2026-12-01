'use client';
/** Экрани 3 — Тақвим */
import { t, months, monthsShort, weekdaysShort, weekdaysMini } from '@/lib/i18n';
import { useMemo, useState } from 'react';
import { ChevronLeft, ChevronRight, Lock } from 'lucide-react';
import { fmtMoney, fmtTime, zonedParts } from '@tj/shared';
import { useApp, isEditable, type Trade } from '@/store/app';
import { CountUp } from '../ui/misc';

interface DayInfo { pnl: number; rr: number; items: Trade[]; locked: boolean }

export function CalendarView() {
  const { trades, activePair, profile, setView, selectTrade } = useApp();
  const tz = profile?.timezone;
  const now = zonedParts(new Date(), tz);
  const [ym, setYm] = useState({ y: now.y, m: now.m - 1 });
  const [selDay, setSelDay] = useState<number>(now.d);

  const dayMap = useMemo(() => {
    const m = new Map<number, DayInfo>();
    for (const t of trades) {
      if (t.pair !== activePair) continue;
      const p = zonedParts(t.opened_at, tz);
      if (p.y !== ym.y || p.m - 1 !== ym.m) continue;
      const d = m.get(p.d) ?? { pnl: 0, rr: 0, items: [], locked: true };
      d.pnl += t.pnl; d.rr += t.rr; d.items.push(t);
      if (isEditable(t, tz)) d.locked = false;
      m.set(p.d, d);
    }
    for (const d of m.values()) d.items.sort((a, b) => a.opened_at.localeCompare(b.opened_at));
    return m;
  }, [trades, activePair, ym, tz]);

  const monthPnl = [...dayMap.values()].reduce((s, d) => s + d.pnl, 0);
  const winDays = [...dayMap.values()].filter((d) => d.pnl > 0).length;
  const best = Math.max(0, ...[...dayMap.values()].map((d) => d.pnl));

  const offset = (new Date(Date.UTC(ym.y, ym.m, 1)).getUTCDay() + 6) % 7;
  const days = new Date(Date.UTC(ym.y, ym.m + 1, 0)).getUTCDate();
  const cells: Array<number | null> = [...Array(offset).fill(null), ...Array.from({ length: days }, (_, i) => i + 1)];
  while (cells.length % 7) cells.push(null);
  const weeks = Array.from({ length: cells.length / 7 }, (_, w) => cells.slice(w * 7, w * 7 + 7));

  const shift = (d: number) => setYm((p) => { const m = p.m + d; return { y: p.y + Math.floor(m / 12), m: ((m % 12) + 12) % 12 }; });
  const open = (id: string) => { setView('journal'); selectTrade(id); };
  const sign = (v: number, dp = 0) => `${v >= 0 ? '+$' : '-$'}${Math.abs(v).toFixed(dp)}`;

  const selInfo = dayMap.get(selDay);
  const selWeek = weeks.find((w) => w.includes(selDay)) ?? [];
  const weekPnl = selWeek.reduce<number>((s, d) => s + (d ? dayMap.get(d)?.pnl ?? 0 : 0), 0);

  return (
    <main className="flex-1 overflow-y-auto bg-canvas px-3 py-4 sm:px-4">
      <div className="animate-view mx-auto flex max-w-5xl flex-col gap-4 pb-6">
        <div className="flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <button type="button" onClick={() => shift(-1)} aria-label={t("Моҳи пешина")} className="p-1 text-txt-secondary hover:text-txt-primary active:scale-90"><ChevronLeft className="h-4 w-4" strokeWidth={1.5} /></button>
            <h1 className="min-w-[110px] text-center text-base font-semibold text-txt-primary">{months()[ym.m]} <span className="num font-mono">{ym.y}</span></h1>
            <button type="button" onClick={() => shift(1)} aria-label={t("Моҳи оянда")} className="p-1 text-txt-secondary hover:text-txt-primary active:scale-90"><ChevronRight className="h-4 w-4" strokeWidth={1.5} /></button>
            <span className="ml-1 rounded-pill border border-hairline bg-surface px-2 py-0.5 font-mono text-[11px] text-emerald">{activePair}</span>
          </div>
          <div className="hidden items-center gap-3 text-[11px] text-txt-secondary sm:flex">
            <span className="flex items-center gap-1.5"><span className="h-2 w-2 rounded-full bg-emerald" />{t("Фоида")}</span>
            <span className="flex items-center gap-1.5"><span className="h-2 w-2 rounded-full bg-danger" />{t("Зарар")}</span>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <Kpi label={t("Натиҷаи моҳ")}><CountUp key={`${ym.y}-${ym.m}-p`} value={monthPnl} format={(v) => fmtMoney(v, true)} className={`font-mono text-lg font-semibold ${monthPnl >= 0 ? 'text-emerald' : 'text-danger'}`} /></Kpi>
          <Kpi label={t("Рӯзҳои фаъол")}><CountUp key={`${ym.y}-${ym.m}-a`} value={dayMap.size} format={(v) => String(Math.round(v))} className="font-mono text-lg font-semibold text-txt-primary" /></Kpi>
          <Kpi label={t("Рӯзҳои фоида")}><CountUp key={`${ym.y}-${ym.m}-w`} value={winDays} format={(v) => String(Math.round(v))} className="font-mono text-lg font-semibold text-emerald" /></Kpi>
          <Kpi label={t("Беҳтарин рӯз")}><CountUp key={`${ym.y}-${ym.m}-b`} value={best} format={(v) => fmtMoney(v, true)} className="font-mono text-lg font-semibold text-emerald" /></Kpi>
        </div>

        {/* Десктоп: 8 сутун */}
        <div className="hidden rounded-card border border-hairline bg-surface p-4 md:block">
          <div className="mb-2 grid grid-cols-8 gap-2 text-center text-[11px] font-medium text-txt-secondary">
            {weekdaysShort().map((d) => <div key={d} className="py-1">{d}</div>)}<div className="py-1 text-emerald">{t("Ҳафта")}</div>
          </div>
          <div className="flex flex-col gap-2">
            {weeks.map((w, wi) => {
              const items = w.flatMap((d) => (d ? dayMap.get(d)?.items ?? [] : []));
              const wp = items.reduce((s, t) => s + t.pnl, 0);
              return (
                <div key={wi} className="grid grid-cols-8 gap-2">
                  {w.map((d, i) => {
                    if (!d) return <div key={i} className="h-[78px] rounded-ctl border border-hairline/40 bg-canvas/40" />;
                    const info = dayMap.get(d);
                    if (!info) return <div key={i} className="flex h-[78px] flex-col justify-between rounded-ctl border border-hairline bg-canvas p-2"><span className="num font-mono text-[11px] text-txt-muted">{d}</span></div>;
                    const win = info.pnl >= 0;
                    return (
                      <button key={i} type="button" onClick={() => open(info.items[0]!.id)} className="relative flex h-[78px] flex-col justify-between overflow-hidden rounded-ctl border border-hairline bg-canvas p-2 text-left transition-colors hover:border-active">
                        <span className={`absolute left-0 right-0 top-0 h-[2px] ${win ? 'bg-emerald' : 'bg-danger'}`} />
                        <div className="flex w-full items-center justify-between"><span className="num font-mono text-[11px] font-medium text-txt-primary">{d}</span>{info.locked && <Lock className="h-3 w-3 text-txt-muted" strokeWidth={1.5} />}</div>
                        <div className="num flex flex-col font-mono leading-tight">
                          <span className={`text-xs font-semibold ${win ? 'text-emerald' : 'text-danger'}`}>{sign(info.pnl)}</span>
                          <span className="mt-0.5 text-[10px] text-txt-secondary">{info.rr >= 0 ? '+' : ''}{info.rr.toFixed(1)}R  {info.items.length}</span>
                        </div>
                      </button>
                    );
                  })}
                  <div className="flex h-[78px] flex-col justify-between rounded-ctl border border-hairline bg-elevated/45 p-2">
                    <span className="text-[10px] text-txt-muted">{t("Ҳафта")} {wi + 1}</span>
                    {items.length ? <div className="num font-mono leading-tight"><span className={`block text-xs font-semibold ${wp >= 0 ? 'text-emerald' : 'text-danger'}`}>{sign(wp)}</span><span className="text-[10px] text-txt-secondary">{items.length}  {t("савдо")}</span></div> : <span className="font-mono text-[11px] text-txt-muted">—</span>}
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        {/* Мобилӣ: 7 сутун + карти рӯз */}
        <div className="flex flex-col gap-3 md:hidden">
          <div className="rounded-card border border-hairline bg-surface p-3">
            <div className="mb-2 grid grid-cols-7 gap-1.5 text-center text-[10px] font-medium text-txt-secondary">{weekdaysMini().map((d) => <div key={d}>{d}</div>)}</div>
            <div className="grid grid-cols-7 gap-1.5">
              {cells.map((d, i) => {
                if (!d) return <div key={i} className="h-12 rounded-ctl bg-canvas/30" />;
                const info = dayMap.get(d), sel = d === selDay;
                return (
                  <button key={i} type="button" onClick={() => setSelDay(d)} className={`relative flex h-12 flex-col items-center justify-center gap-0.5 overflow-hidden rounded-ctl border ${sel ? 'border-emerald bg-elevated/75' : 'border-hairline bg-canvas'}`}>
                    <span className={`num font-mono text-[11px] ${info ? 'font-medium text-txt-primary' : 'text-txt-muted'}`}>{d}</span>
                    {info && <><span className={`num font-mono text-[9px] font-semibold ${info.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{(info.pnl >= 0 ? '+' : '-') + Math.abs(info.pnl).toFixed(0)}</span><span className={`absolute bottom-0 left-0 right-0 h-[2px] ${info.pnl >= 0 ? 'bg-emerald' : 'bg-danger'}`} /></>}
                  </button>
                );
              })}
            </div>
          </div>
          <div className="flex flex-col gap-3 rounded-card border border-hairline bg-surface p-4">
            <div className="flex items-center justify-between border-b border-hairline pb-2.5">
              <div>
                <span className="num block font-mono text-xs font-semibold text-txt-primary">{selDay} {monthsShort()[ym.m]} {ym.y}</span>
                <span className="num font-mono text-[10px] text-txt-secondary">{selInfo ? `${selInfo.rr >= 0 ? '+' : ''}${selInfo.rr.toFixed(1)}R  ${fmtMoney(selInfo.pnl, true)}` : t("Тафсилоти рӯз")}</span>
              </div>
              <div className="num text-right font-mono"><span className="block text-[10px] text-txt-muted">{t("Ҳафта")}</span><span className={`text-xs font-semibold ${weekPnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{sign(weekPnl)}</span></div>
            </div>
            {!selInfo ? <div className="py-3 text-center text-xs text-txt-muted">{t("Дар ин рӯз савдо сабт нашудааст")}</div> : (
              <div className="flex flex-col gap-2">
                {selInfo.items.map((t) => (
                  <button key={t.id} type="button" onClick={() => open(t.id)} className="flex items-center justify-between rounded-ctl border border-hairline bg-canvas p-2.5 text-left transition-colors hover:border-active">
                    <div className="flex items-center gap-2.5">
                      <span className={`font-mono text-[11px] font-semibold ${t.direction === 'BUY' ? 'text-emerald' : 'text-danger'}`}>{t.direction}</span>
                      <span className="num font-mono text-[11px] text-txt-secondary">{fmtTime(t.opened_at, tz)}</span>
                      <span className="text-[11px] text-txt-secondary">{t.mood ?? ''}</span>
                    </div>
                    <span className={`num font-mono text-xs font-semibold ${t.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(t.pnl, true)}</span>
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </main>
  );
}

function Kpi({ label, children }: { label: string; children: React.ReactNode }) {
  return <div className="flex flex-col gap-1 rounded-ctl border border-hairline bg-surface p-3.5"><span className="text-[11px] text-txt-secondary">{label}</span>{children}</div>;
}
