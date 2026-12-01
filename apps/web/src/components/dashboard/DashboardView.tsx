'use client';
/** Экрани 2 — Дашборд */
import { useMemo, useRef, useState } from 'react';
import { ShieldAlert, ChevronDown } from 'lucide-react';
import { t } from '@/lib/i18n';
import { portfolioStats, groupBreakdown, SESSION_LABELS, fmtMoney, fmtDateShort, fmtTime, round, type StatTrade } from '@tj/shared';
import { useApp, todayIso, tradeDayIso } from '@/store/app';
import { CountUp } from '../ui/misc';

export function DashboardView() {
  const { trades, offloaded, profile, activePair } = useApp();
  const tz = profile?.timezone;
  const manual = profile?.manual_balance ?? 10000;

  const all: StatTrade[] = useMemo(() => [
    ...trades.filter((t) => t.status === 'CLOSED').map((t) => ({ ...t })),
    ...offloaded.map((o) => ({ pnl: o.pnl, rr: o.rr, opened_at: o.opened_at, session: o.session ?? undefined, mood: o.mood, tags: o.tags, discipline_score: o.discipline_score, pair: o.pair })),
  ], [trades, offloaded]);
  const pairList = useMemo(() => all.filter((t) => (t as { pair?: string }).pair === activePair), [all, activePair]);
  const balance = round(manual + all.reduce((s, t) => s + t.pnl, 0));
  const st = portfolioStats(pairList, manual);

  const today = todayIso(tz);
  const todayPnl = trades.filter((t) => t.status === 'CLOSED' && tradeDayIso(t, tz) === today).reduce((s, t) => s + t.pnl, 0);
  const limitPct = profile?.daily_loss_limit_pct ?? 3;
  const todayPct = balance > 0 ? (todayPnl / (balance - todayPnl)) * 100 : 0;
  const used = todayPnl < 0 ? Math.min(100, (Math.abs(todayPct) / limitPct) * 100) : 0;
  const guardColor = used >= 100 ? 'bg-danger' : used >= 60 ? 'bg-amber' : 'bg-emerald';
  const guardText = used >= 100 ? 'text-danger' : used >= 60 ? 'text-amber' : 'text-emerald';

  const sessions = groupBreakdown(pairList, (t) => SESSION_LABELS[t.session as keyof typeof SESSION_LABELS] ?? null);
  const moods = groupBreakdown(pairList, (t) => t.mood);
  const tags = groupBreakdown(pairList, (t) => t.tags);
  const full = pairList.filter((t) => (t.discipline_score ?? 0) >= 100), broken = pairList.filter((t) => (t.discipline_score ?? 0) < 100);
  const discAvg = pairList.length ? Math.round(pairList.reduce((s, t) => s + (t.discipline_score ?? 0), 0) / pairList.length) : 0;

  return (
    <main className="flex-1 overflow-y-auto bg-canvas px-3 py-4 sm:px-4">
      <div className="animate-view mx-auto flex max-w-5xl flex-col gap-4 pb-6">
        <div className="flex items-end justify-end gap-3">
          <div className="text-right">
            <span className="block text-[10px] text-txt-secondary">{t("Баланси ҷорӣ")}</span>
            <CountUp value={balance} format={(v) => fmtMoney(v)} className="font-mono text-base font-semibold text-txt-primary sm:text-lg" />
          </div>
        </div>

        <div className="flex flex-col gap-2 rounded-card border border-hairline bg-surface px-4 py-3">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex items-center gap-2">
              <ShieldAlert className={`h-4 w-4 ${guardText}`} strokeWidth={1.5} />
              <span className="font-medium text-txt-primary">{t("Лимити рӯзона")}</span>
              <span className={`num font-mono font-semibold ${todayPnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(todayPnl, true)}</span>
            </div>
            <span className="num font-mono text-[11px] text-txt-secondary">{todayPct.toFixed(1)}% / -{limitPct.toFixed(1)}%</span>
          </div>
          <div className="h-[2px] w-full overflow-hidden rounded-full bg-canvas"><div className={`h-full ${guardColor} transition-all duration-500`} style={{ width: `${used}%` }} /></div>
        </div>

        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <Kpi label={t("Фоидаи соф")} value={st.netPnl} fmt={(v) => fmtMoney(v, true)} tone={st.netPnl >= 0 ? 'text-emerald' : 'text-danger'} sub={`${manual ? ((st.netPnl / manual) * 100).toFixed(1) : '0.0'}%`} />
          <Kpi label="Win Rate" value={st.winRate} fmt={(v) => `${v.toFixed(1)}%`} sub={`${st.wins} / ${st.losses}`} />
          <Kpi label="Profit Factor" value={st.profitFactor} fmt={(v) => v.toFixed(2)} sub={`${st.avgRR.toFixed(2)}R`} />
          <Kpi label={t("Макс. просадка")} value={-st.maxDrawdown} fmt={(v) => fmtMoney(v)} tone="text-danger" sub={`${st.maxDrawdownPct.toFixed(1)}%`} />
        </div>

        <div className="rounded-card border border-hairline bg-surface p-4">
          <div className="mb-3 flex items-center justify-between"><span className="text-xs font-semibold text-txt-primary">{t("Рушди капитал")}</span><span className="font-mono text-[11px] text-txt-secondary">{activePair}</span></div>
          <EquityCurve trades={pairList} start={manual} tz={tz} />
        </div>

        <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
          <div className="flex flex-col gap-3 rounded-card border border-hairline bg-surface p-4">
            <div className="flex items-center justify-between"><span className="text-xs font-semibold text-txt-primary">{t("Сессияҳои савдо")}</span><span className="font-mono text-[10px] text-txt-muted">WR / PnL</span></div>
            {(["Осиё", "Лондон", "Ню-Йорк"] as const).map((label) => { const g = sessions.find((x) => x.label === label); return <BarRow key={label} label={t(label)} wr={g?.winRate ?? 0} pnl={g?.pnl ?? 0} count={g?.count ?? 0} />; })}
          </div>
          <div className="flex flex-col gap-3 rounded-card border border-hairline bg-surface p-4">
            <div className="flex items-center justify-between"><span className="text-xs font-semibold text-txt-primary">{t("Таъсири интизом")}</span><span className={`num font-mono text-xs font-semibold ${discAvg >= 75 ? 'text-emerald' : 'text-amber'}`}>{discAvg}%</span></div>
            <div className="grid grid-cols-2 gap-2.5">
              <DiscBox label={t("100% риоя")} list={full} tone="text-emerald" />
              <DiscBox label={t("Вайронкунӣ")} list={broken} tone="text-danger" />
            </div>
            <div className="border-t border-hairline pt-2">
              <span className="mb-2 block text-[11px] text-txt-secondary">{t("Беҳтарин тегҳо")}</span>
              <Collapsible items={tags} className="flex flex-col gap-2.5" render={(g) => <BarRow key={g.label} label={g.label} wr={g.winRate} pnl={g.pnl} count={g.count} mono />} empty={<span className="text-[11px] text-txt-muted">—</span>} />
            </div>
          </div>
        </div>

        <div className="rounded-card border border-hairline bg-surface p-4">
          <div className="mb-3 flex items-center justify-between"><span className="text-xs font-semibold text-txt-primary">{t("Ҳолати равонӣ")}</span><span className="font-mono text-[10px] text-txt-muted">WR / PnL</span></div>
          <Collapsible items={moods} className="grid grid-cols-1 gap-3.5 sm:grid-cols-2" render={(g) => <BarRow key={g.label} label={g.label} wr={g.winRate} pnl={g.pnl} count={g.count} />} empty={<span className="text-[11px] text-txt-muted">{t('Ҳанӯз маълумот нест')}</span>} />
        </div>
        {offloaded.length > 0 && <p className="text-center text-[10px] text-txt-muted">{t("Омор")} {offloaded.length}  {t("савдои архивии телефонро низ дар бар мегирад")}</p>}
      </div>
    </main>
  );
}

/** Рӯйхат: то 6 банд; агар зиёд бошад — тирчаи хурд дар маркази поён барои кушодан */
function Collapsible<T>({ items, render, className, empty, limit = 6 }: { items: T[]; render: (x: T) => React.ReactNode; className: string; empty: React.ReactNode; limit?: number }) {
  const [open, setOpen] = useState(false);
  if (!items.length) return <>{empty}</>;
  const shown = open ? items : items.slice(0, limit);
  return (
    <div className="flex flex-col">
      <div className={className}>{shown.map(render)}</div>
      {items.length > limit && (
        <button type="button" onClick={() => setOpen((v) => !v)} aria-label={open ? t('Пинҳон кардан') : t('Ҳамаро нишон додан')}
          className="mx-auto mt-2 flex items-center gap-1 p-1 text-txt-muted transition-colors hover:text-txt-primary">
          {!open && <span className="num font-mono text-[10px]">+{items.length - limit}</span>}
          <ChevronDown className={`h-4 w-4 transition-transform duration-200 ${open ? 'rotate-180' : ''}`} strokeWidth={1.5} />
        </button>
      )}
    </div>
  );
}

function Kpi({ label, value, fmt, tone = 'text-txt-primary', sub }: { label: string; value: number; fmt: (v: number) => string; tone?: string; sub: string }) {
  return (
    <div className="flex flex-col gap-1 rounded-ctl border border-hairline bg-surface p-4">
      <span className="text-[11px] text-txt-secondary">{label}</span>
      <CountUp value={value} format={fmt} className={`font-mono text-lg font-semibold sm:text-xl ${tone}`} />
      <span className="num font-mono text-[11px] text-txt-muted">{sub}</span>
    </div>
  );
}

function BarRow({ label, wr, pnl, count, mono = false }: { label: string; wr: number; pnl: number; count: number; mono?: boolean }) {
  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex items-center justify-between text-xs">
        <span className={`text-txt-primary ${mono ? 'font-mono text-[11px]' : ''}`}>{label} <span className="num font-mono text-[10px] text-txt-muted">{count}</span></span>
        <span className="num font-mono text-[11px]"><span className="text-txt-secondary">{wr.toFixed(0)}%</span>  <span className={pnl >= 0 ? 'text-emerald' : 'text-danger'}>{fmtMoney(pnl, true)}</span></span>
      </div>
      <div className="h-[2px] w-full overflow-hidden rounded-full bg-canvas"><div className={`h-full ${pnl >= 0 ? 'bg-emerald' : 'bg-danger'} transition-all duration-700`} style={{ width: `${Math.max(2, Math.min(100, wr))}%` }} /></div>
    </div>
  );
}

function DiscBox({ label, list, tone }: { label: string; list: StatTrade[]; tone: string }) {
  const pnl = list.reduce((s, t) => s + t.pnl, 0);
  const wr = list.length ? (list.filter((t) => t.pnl > 0).length / list.length) * 100 : 0;
  return (
    <div className="rounded-ctl border border-hairline bg-canvas p-3">
      <span className="block text-[10px] text-txt-secondary">{label}</span>
      <span className={`num mt-1 block font-mono text-sm font-semibold ${pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(pnl, true)}</span>
      <span className={`num font-mono text-[10px] ${tone}`}>{wr.toFixed(0)}% WR  {list.length}</span>
    </div>
  );
}

/** Каҷхаттаи капитал (SVG, бе градиент). Тамғаҳои Y дар сутуни алоҳида; тамғаҳои X худкор тунук мешаванд */
function EquityCurve({ trades, start, tz }: { trades: StatTrade[]; start: number; tz?: string }) {
  const ref = useRef<HTMLDivElement>(null);
  const [hover, setHover] = useState<number | null>(null);
  const pts = useMemo(() => {
    const chrono = [...trades].sort((a, b) => a.opened_at.localeCompare(b.opened_at));
    let eq = start;
    return [{ v: start, d: chrono[0]?.opened_at ?? new Date().toISOString(), pnl: 0, pair: '' }, ...chrono.map((x) => ({ v: (eq += x.pnl), d: x.opened_at, pnl: x.pnl, pair: (x as { pair?: string }).pair ?? '' }))];
  }, [trades, start]);
  if (pts.length < 2) return <div className="flex h-[210px] items-center justify-center text-xs text-txt-muted sm:h-[240px]">{t("Ҳанӯз савдои басташуда нест")}</div>;
  const W = 1000, H = 1000, PAD = 0.06;
  const lo = Math.min(...pts.map((p) => p.v)), hi = Math.max(...pts.map((p) => p.v));
  const span = hi - lo || Math.max(1, Math.abs(hi) * 0.01);
  const min = lo - span * PAD, max = hi + span * PAD;
  const xf = (i: number) => i / (pts.length - 1);
  const yf = (v: number) => 1 - (v - min) / (max - min);
  const path = pts.map((p, i) => `${i ? 'L' : 'M'}${(xf(i) * W).toFixed(1)},${(yf(p.v) * H).toFixed(1)}`).join(' ');
  const up = pts[pts.length - 1]!.v >= start;
  const every = Math.max(1, Math.ceil((pts.length - 1) / 5));
  const ticks = [hi, (hi + lo) / 2, lo];
  const onMove = (e: React.PointerEvent) => {
    const r = ref.current!.getBoundingClientRect();
    setHover(Math.max(0, Math.min(pts.length - 1, Math.round(((e.clientX - r.left) / r.width) * (pts.length - 1)))));
  };
  const h = hover != null ? pts[hover]! : null;
  const money = (v: number) => (Math.abs(v) >= 1e5 ? `$${(v / 1000).toFixed(0)}k` : fmtMoney(v).replace('.00', ''));
  const shortDate = (d: string) => fmtDateShort(d, tz).split(' ').slice(0, 2).join(' ');
  return (
    <div className="grid h-[210px] grid-cols-[1fr_56px] grid-rows-[1fr_18px] sm:h-[240px]">
      <div ref={ref} className="relative min-w-0 cursor-crosshair touch-pan-y select-none" onPointerMove={onMove} onPointerDown={(e) => { onMove(e); (e.currentTarget as HTMLElement).setPointerCapture?.(e.pointerId); }} onPointerLeave={(e) => { if (e.pointerType === 'mouse') setHover(null); }}>
        <svg viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" className="absolute inset-0 h-full w-full overflow-visible">
          {ticks.map((v, i) => <line key={i} x1={0} x2={W} y1={yf(v) * H} y2={yf(v) * H} stroke="#1A1E26" strokeWidth="1" vectorEffect="non-scaling-stroke" />)}
          <line x1={0} x2={W} y1={yf(start) * H} y2={yf(start) * H} stroke="#323846" strokeDasharray="4 4" strokeWidth="1" vectorEffect="non-scaling-stroke" />
          <path d={path} fill="none" stroke={up ? '#3ECF8E' : '#E05A5A'} strokeWidth="1.75" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
          {h && <line x1={xf(hover!) * W} x2={xf(hover!) * W} y1={0} y2={H} stroke="#323846" strokeWidth="1" vectorEffect="non-scaling-stroke" />}
        </svg>
        {h && (
          <>
            <span className="pointer-events-none absolute h-2 w-2 -translate-x-1/2 -translate-y-1/2 rounded-full border border-canvas bg-emerald" style={{ left: `${xf(hover!) * 100}%`, top: `${yf(h.v) * 100}%` }} />
            <div className="pointer-events-none absolute z-10 rounded-ctl border border-hairline bg-canvas px-2.5 py-1.5 font-mono text-[11px]" style={{ left: `${xf(hover!) * 100}%`, top: `${yf(h.v) * 100}%`, transform: `translate(${xf(hover!) > 0.6 ? 'calc(-100% - 10px)' : '10px'}, -110%)` }}>
              <div className="num whitespace-nowrap text-[10px] text-txt-secondary">{fmtDateShort(h.d, tz)} · {fmtTime(h.d, tz)}</div>
              {hover! > 0 && <div className={`num whitespace-nowrap ${h.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{h.pair} {fmtMoney(h.pnl, true)}</div>}
              <div className="num whitespace-nowrap font-semibold text-txt-primary">{t('Баланс')}: {fmtMoney(h.v)}</div>
            </div>
          </>
        )}
      </div>
      <div className="relative">
        {ticks.map((v, i) => <span key={i} className="num absolute right-0 -translate-y-1/2 font-mono text-[10px] text-txt-muted" style={{ top: `${yf(v) * 100}%` }}>{money(v)}</span>)}
      </div>
      <div className="relative">
        {pts.map((p, i) => ((i % every === 0 && i > 0 && i < pts.length - 1) || i === pts.length - 1 ? (
          <span key={i} className={`num absolute bottom-0 whitespace-nowrap font-mono text-[9px] text-txt-muted ${i === pts.length - 1 ? '-translate-x-full' : '-translate-x-1/2'}`} style={{ left: `${xf(i) * 100}%` }}>{shortDate(p.d)}</span>
        ) : null))}
      </div>
    </div>
  );
}
