'use client';
/** Drawer-и чапи савдоҳо: ҷустуҷӯ + филтр (Натиҷа, Самт, Майдон) + сарлавҳаҳои санаи КАЛОН */
import { t } from '@/lib/i18n';
import { useEffect, useMemo, useRef, useState } from 'react';
import { Search, SlidersHorizontal, X, Lock, Inbox, SearchX, Smartphone } from 'lucide-react';
import { fmtDateHeader, fmtMoney, fmtPrice, fmtTime, SESSION_LABELS } from '@tj/shared';
import { useApp, isEditable, todayIso, tradeDayIso } from '@/store/app';
import { useIsDesktop } from '@/hooks/useMediaQuery';
import { useDrawerGesture, applyDrawer, DRAWER_W } from '@/hooks/useDrawerGesture';
import { InAppSelect } from './ui/Popover';

type Scope = 'all' | 'note' | 'psych' | 'tag';
const SESSION_SHORT: Record<string, string> = { Asia: 'AS', London: 'LN', NewYork: 'NY' };

export function TradesDrawer() {
  const s = useApp();
  const desktop = useIsDesktop();
  const drawerRef = useRef<HTMLElement>(null);
  const backdropRef = useRef<HTMLDivElement>(null);
  const [query, setQuery] = useState('');
  const [showFilter, setShowFilter] = useState(false);
  const [result, setResult] = useState<'all' | 'win' | 'loss'>('all');
  const [side, setSide] = useState<'all' | 'BUY' | 'SELL'>('all');
  const [scope, setScope] = useState<Scope>('all');
  const tz = s.profile?.timezone;

  useDrawerGesture({
    enabled: () => { const st = useApp.getState(); return !desktop && st.view !== 'ai' && !st.newTradeOpen && !st.settingsOpen && !st.lightbox && !st.chartFullscreen && !st.popover; },
    isOpen: () => useApp.getState().drawerOpen,
    setOpen: (o) => useApp.getState().set({ drawerOpen: o }),
    drawer: () => drawerRef.current,
    backdrop: () => backdropRef.current,
  });
  useEffect(() => { if (!desktop) applyDrawer(drawerRef.current, backdropRef.current, s.drawerOpen); }, [s.drawerOpen, desktop]);
  useEffect(() => { if (desktop && drawerRef.current) { drawerRef.current.style.transform = ''; drawerRef.current.style.transition = ''; } }, [desktop]);

  const list = useMemo(() => {
    const q = query.trim().toLowerCase();
    return s.trades.filter((t) => {
      if (t.pair !== s.activePair) return false;
      if (result === 'win' && t.pnl < 0) return false;
      if (result === 'loss' && t.pnl >= 0) return false;
      if (side !== 'all' && t.direction !== side) return false;
      if (!q) return true;
      const note = t.note.toLowerCase(), mood = (t.mood ?? '').toLowerCase(), tags = t.tags.join(' ').toLowerCase();
      if (scope === 'note') return note.includes(q);
      if (scope === 'psych') return mood.includes(q);
      if (scope === 'tag') return tags.includes(q);
      return note.includes(q) || mood.includes(q) || tags.includes(q) || t.direction.toLowerCase().includes(q) || String(t.pnl).includes(q);
    });
  }, [s.trades, s.activePair, query, result, side, scope]);

  const offloaded = useMemo(() => s.offloaded.filter((o) => o.pair === s.activePair && !query && result === 'all' && side === 'all'), [s.offloaded, s.activePair, query, result, side]);
  const groups = useMemo(() => {
    const m = new Map<string, typeof list>();
    for (const t of list) { const d = tradeDayIso(t, tz); m.set(d, [...(m.get(d) ?? []), t]); }
    return [...m.entries()];
  }, [list, tz]);
  const today = todayIso(tz);
  const dec = s.instrument(s.activePair)?.decimals ?? 2;
  const hasFilters = !!query || result !== 'all' || side !== 'all' || scope !== 'all';
  const reset = () => { setQuery(''); setResult('all'); setSide('all'); setScope('all'); };
  const hidden = desktop && !s.desktopDrawer;

  const Seg = <T extends string>({ value, cur, set, children, mono }: { value: T; cur: T; set: (v: T) => void; children: React.ReactNode; mono?: boolean }) => (
    <button type="button" onClick={() => set(value)} className={`rounded-pill border px-2 py-0.5 ${mono ? 'font-mono' : ''} ${cur === value ? 'border-emerald bg-emerald/10 text-emerald' : 'border-hairline text-txt-secondary hover:text-txt-primary'}`}>{children}</button>
  );

  return (
    <>
      {!desktop && <div ref={backdropRef} onClick={() => s.set({ drawerOpen: false })} className="fixed inset-x-0 bottom-14 top-12 z-20 bg-canvas" style={{ display: 'none', opacity: 0 }} />}
      <aside ref={drawerRef}
        className={`drawer-gpu flex flex-col overflow-hidden border-r border-hairline bg-surface ${desktop ? `static shrink-0 transition-[width] duration-200 ${hidden ? 'w-0 border-r-0' : 'w-[280px]'}` : 'fixed bottom-14 left-0 top-12 z-30 w-[280px]'}`}
        style={desktop ? undefined : { transform: `translate3d(-${DRAWER_W}px,0,0)` }}>
        <div className="w-[280px] shrink-0 border-b border-hairline p-3">
          <div className="flex items-center gap-2">
            <div className="relative flex flex-1 items-center">
              <Search className="pointer-events-none absolute left-2.5 h-3.5 w-3.5 text-txt-muted" strokeWidth={1.5} />
              <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder={t("Ҷустуҷӯ...")} className="w-full rounded-ctl border border-hairline bg-canvas py-1.5 pl-8 pr-7 text-xs text-txt-primary placeholder:text-txt-muted" />
              {query && <button type="button" onClick={() => setQuery('')} aria-label={t("Тоза")} className="absolute right-2 text-txt-muted hover:text-txt-primary"><X className="h-3 w-3" strokeWidth={1.75} /></button>}
            </div>
            <button type="button" onClick={() => setShowFilter((v) => !v)} aria-label={t("Филтр")} title={t("Филтр")} className="relative shrink-0 p-1.5 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90">
              <SlidersHorizontal className="h-4 w-4" strokeWidth={1.5} />
              {hasFilters && <span className="absolute right-1 top-1 h-1.5 w-1.5 rounded-full bg-emerald" />}
            </button>
          </div>
          {showFilter && (
            <div className="animate-pop mt-3 flex flex-col gap-2.5 border-t border-hairline pt-3 text-[11px]">
              <div className="flex items-center justify-between gap-2"><span className="text-txt-muted">{t("Натиҷа")}</span>
                <div className="flex gap-1"><Seg value="all" cur={result} set={setResult}>{t("Ҳама")}</Seg><Seg value="win" cur={result} set={setResult}>{t("Фоида")}</Seg><Seg value="loss" cur={result} set={setResult}>{t("Минус")}</Seg></div></div>
              <div className="flex items-center justify-between gap-2"><span className="text-txt-muted">{t("Самт")}</span>
                <div className="flex gap-1"><Seg value="all" cur={side} set={setSide}>{t("Ҳама")}</Seg><Seg value="BUY" cur={side} set={setSide} mono>BUY</Seg><Seg value="SELL" cur={side} set={setSide} mono>SELL</Seg></div></div>
              <div className="flex items-center justify-between gap-2"><span className="text-txt-muted">{t("Майдон")}</span>
                <InAppSelect<Scope> id="drawer-scope" value={scope} mono={false} align="right" onChange={setScope}
                  options={[{ value: 'all', label: t("Ҳама") }, { value: 'note', label: t("Заметка") }, { value: 'psych', label: t("Ҳолат") }, { value: 'tag', label: t("Тег") }]} buttonClass="px-2 py-0.5 text-[11px]" /></div>
              <div className="flex justify-end"><button type="button" onClick={reset} className="text-txt-secondary transition-colors hover:text-emerald">{t("Тоза кардан")}</button></div>
            </div>
          )}
        </div>

        <div className="w-[280px] flex-1 overflow-y-auto">
          {!list.length && !offloaded.length ? (
            <div className="flex flex-col items-center justify-center gap-2.5 p-6 text-center">
              {hasFilters ? <SearchX className="h-6 w-6 text-txt-muted" strokeWidth={1.5} /> : <Inbox className="h-6 w-6 text-txt-muted" strokeWidth={1.5} />}
              <p className="text-xs text-txt-secondary">{hasFilters ? t("Сабт ёфт нашуд") : t('Барои {pair} сабт нест', { pair: s.activePair })}</p>
              <button type="button" onClick={hasFilters ? reset : () => s.set({ newTradeOpen: true })} className="rounded-ctl border border-hairline px-3 py-1.5 text-[11px] text-emerald transition-colors hover:border-emerald">
                {hasFilters ? t("Тоза кардан") : t("+ Сабти аввал")}
              </button>
            </div>
          ) : (
            <>
              {groups.map(([day, items]) => (
                <div key={day}>
                  <div className="flex items-center justify-between border-b border-hairline bg-canvas px-4 py-2 font-mono text-[10px] tracking-wide">
                    <span className={day === today ? 'font-medium text-txt-primary' : 'text-txt-muted'}>{fmtDateHeader(items[0]!.opened_at, tz)}</span>
                    {day === today && <span className="font-sans text-[10px] font-medium text-emerald">{t("Имрӯз")}</span>}
                  </div>
                  {items.map((t) => {
                    const active = t.id === s.selectedTradeId;
                    const win = t.pnl >= 0;
                    return (
                      <button key={t.id} type="button" onClick={() => { if (s.view !== 'journal') s.setView('journal'); s.selectTrade(t.id); }}
                        className={`relative block w-full border-b border-hairline px-4 py-3 text-left transition-colors ${active ? 'bg-elevated/75' : 'hover:bg-elevated/35'}`}>
                        {active && <span className="absolute bottom-0 left-0 top-0 w-[2px] bg-emerald" />}
                        <div className="mb-1 flex items-center justify-between">
                          <div className="flex items-center gap-2">
                            <span className={`font-mono text-[11px] font-semibold ${t.direction === 'BUY' ? 'text-emerald' : 'text-danger'}`}>{t.direction}</span>
                            <span className="num font-mono text-[11px] text-txt-secondary">{fmtTime(t.opened_at, tz)}</span>
                            <span title={SESSION_LABELS[t.session]} className="rounded-[4px] border border-hairline bg-canvas px-1.5 py-0.5 font-mono text-[9px] text-txt-muted">{SESSION_SHORT[t.session]}</span>
                            {t.status === 'OPEN' && <span className="font-mono text-[9px] text-amber">OPEN</span>}
                          </div>
                          <span className={`num font-mono text-xs font-semibold ${win ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(t.pnl, true)}</span>
                        </div>
                        <div className="num flex items-center justify-between font-mono text-[11px] text-txt-muted">
                          <span>{fmtPrice(t.entry_price, dec)} → {fmtPrice(t.exit_price, dec)}</span>
                          <span className="flex items-center gap-2">
                            <span className={win ? 'text-emerald/85' : 'text-danger/85'}>{t.rr >= 0 ? '+' : ''}{t.rr.toFixed(1)}R</span>
                            {!isEditable(t, tz) && <Lock className="h-3 w-3" strokeWidth={1.5} />}
                          </span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              ))}
              {offloaded.length > 0 && (
                <>
                  <div className="flex items-center gap-1.5 border-b border-hairline bg-canvas px-4 py-2 font-mono text-[10px] tracking-wide text-txt-muted">
                    <Smartphone className="h-3 w-3" strokeWidth={1.5} /> <span>{t("АРХИВ ДАР ТЕЛЕФОН")}</span>
                  </div>
                  {offloaded.map((o) => (
                    <div key={o.trade_id} className="border-b border-hairline px-4 py-2.5 opacity-70">
                      <div className="flex items-center justify-between">
                        <span className="num font-mono text-[11px] text-txt-secondary"><span className={o.direction === 'BUY' ? 'text-emerald' : 'text-danger'}>{o.direction}</span> {fmtDateHeader(o.opened_at, tz)}</span>
                        <span className={`num font-mono text-[11px] ${o.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(o.pnl, true)}</span>
                      </div>
                    </div>
                  ))}
                </>
              )}
            </>
          )}
        </div>
      </aside>
    </>
  );
}
