'use client';
/**
 * Интихобгари универсалии асбоб: холӣ → пинкардашуда/охирин + 60 пешфарз бо табҳо;
 * ≥ 1 ҳарф (220ms debounce) → ҷустуҷӯи зинда дар 300+ фючерсҳои OKX USDT-SWAP ва ҳамаи бозорҳои Yahoo.
 */
import { t } from '@/lib/i18n';
import { useEffect, useMemo, useRef, useState } from 'react';
import { ChevronDown, Search, Star, X, Loader2 } from 'lucide-react';
import { CATEGORY_LABELS, FEATURED_INSTRUMENTS, categoryOf, type Instrument, type InstrumentCategory } from '@tj/shared';
import { useApp } from '@/store/app';
import { api } from '@/lib/client/api';
import { track } from '@/lib/client/telemetry';
import { usePopover } from './ui/Popover';

const TABS: InstrumentCategory[] = ['featured', 'crypto', 'forex', 'index_metal', 'stock'];
const CLASS_BADGE: Record<string, string> = { crypto_perp: 'PERP', crypto_spot: 'SPOT', forex: 'FX', stock: 'STK', index_future: 'IDX', commodity_future: 'CMD' };

export function InstrumentSelector() {
  const { open, toggle, close } = usePopover('instrument');
  const activePair = useApp((s) => s.activePair);
  const [q, setQ] = useState('');
  const [tab, setTab] = useState<InstrumentCategory>('featured');
  const [results, setResults] = useState<Instrument[] | null>(null);
  const [loading, setLoading] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => { if (open) { setTimeout(() => inputRef.current?.focus(), 30); } else { setQ(''); setResults(null); } }, [open]);
  useEffect(() => {
    if (!open) return;
    const onDown = (e: PointerEvent) => { if (ref.current && !ref.current.contains(e.target as Node)) close(); };
    document.addEventListener('pointerdown', onDown);
    return () => document.removeEventListener('pointerdown', onDown);
  }, [open, close]);

  useEffect(() => {
    const term = q.trim();
    if (!term) { setResults(null); setLoading(false); return; }
    setLoading(true);
    const ctrl = new AbortController();
    const t = setTimeout(async () => {
      try {
        const cat = tab === 'featured' ? '' : `&category=${tab}`;
        const r = await api<{ items: Instrument[] }>(`/api/market/search?q=${encodeURIComponent(term)}${cat}`, { signal: ctrl.signal });
        setResults(r.items);
      } catch { if (!ctrl.signal.aborted) setResults([]); }
      finally { if (!ctrl.signal.aborted) setLoading(false); }
    }, 220);
    return () => { clearTimeout(t); ctrl.abort(); };
  }, [q, tab]);

  return (
    <div ref={ref} className="relative flex items-center">
      <button type="button" onClick={toggle} aria-haspopup="listbox" aria-expanded={open}
        className={`flex items-center gap-1.5 rounded-ctl border bg-canvas py-1 pl-2.5 pr-2 font-mono text-xs font-semibold transition-colors ${open ? 'border-active text-emerald' : 'border-hairline text-txt-primary hover:border-active'}`}>
        <span>{activePair}</span>
        <ChevronDown className={`h-3.5 w-3.5 text-txt-secondary transition-transform ${open ? 'rotate-180' : ''}`} strokeWidth={1.5} />
      </button>
      {open && <SearchPanel {...{ q, setQ, tab, setTab, results, loading, inputRef, close }} />}
    </div>
  );
}

function SearchPanel({ q, setQ, tab, setTab, results, loading, inputRef, close }: {
  q: string; setQ: (v: string) => void; tab: InstrumentCategory; setTab: (t: InstrumentCategory) => void;
  results: Instrument[] | null; loading: boolean; inputRef: React.RefObject<HTMLInputElement | null>; close: () => void;
}) {
  const { activePair, recentSymbols, profile, instruments, setActivePair, showToast, set } = useApp();
  const pinned = useMemo(() => profile?.pinned_symbols ?? [], [profile]);

  const featured = useMemo(() => FEATURED_INSTRUMENTS.filter((i) => tab === 'featured' || categoryOf(i.asset_class) === tab), [tab]);
  const quick = useMemo(() => [...new Set([...pinned, ...recentSymbols])].map((s) => instruments[s]).filter(Boolean).slice(0, 8) as Instrument[], [pinned, recentSymbols, instruments]);

  const choose = async (inst: Instrument) => {
    close();
    if (!inst.is_featured) {
      try { await api('/api/market/instruments/ensure', { method: 'POST', json: inst }); }
      catch { showToast(t("Асбоб сабт нашуд"), 'err'); return; }
    }
    track('pair_switch', { pair: inst.symbol, metadata: { from: activePair, asset_class: inst.asset_class } });
    setActivePair(inst.symbol, inst);
  };
  const togglePin = async (sym: string) => {
    const next = pinned.includes(sym) ? pinned.filter((p) => p !== sym) : [sym, ...pinned].slice(0, 20);
    if (profile) set({ profile: { ...profile, pinned_symbols: next } });
    try { await api('/api/profile', { method: 'PATCH', json: { pinned_symbols: next } }); } catch { /* */ }
  };

  const Row = ({ i }: { i: Instrument }) => (
    <div className={`group flex items-center gap-2.5 px-3 py-2 transition-colors hover:bg-elevated ${i.symbol === activePair ? 'bg-elevated/70' : ''}`}>
      <button type="button" onClick={() => choose(i)} className="flex min-w-0 flex-1 items-center gap-2.5 text-left">
        <span className={`w-[84px] shrink-0 truncate font-mono text-xs font-semibold ${i.symbol === activePair ? 'text-emerald' : 'text-txt-primary'}`}>{i.symbol}</span>
        <span className="min-w-0 flex-1 truncate text-[11px] text-txt-secondary">{i.display_name}</span>
        <span className="shrink-0 rounded-pill border border-hairline px-1.5 py-0.5 font-mono text-[9px] text-txt-muted">{CLASS_BADGE[i.asset_class]}</span>
      </button>
      <button type="button" onClick={() => togglePin(i.symbol)} aria-label={t("Пин")} className={`shrink-0 p-0.5 transition-opacity ${pinned.includes(i.symbol) ? 'text-amber' : 'text-txt-muted opacity-0 group-hover:opacity-100 max-lg:opacity-60'}`}>
        <Star className="h-3.5 w-3.5" strokeWidth={1.5} fill={pinned.includes(i.symbol) ? 'currentColor' : 'none'} />
      </button>
    </div>
  );

  return (
    <div className="animate-pop fixed left-3 right-3 top-[52px] z-50 flex max-h-[min(560px,calc(100dvh-120px))] flex-col overflow-hidden rounded-card border border-hairline bg-surface sm:absolute sm:left-0 sm:right-auto sm:top-full sm:mt-1.5 sm:w-[380px]" data-no-drawer-swipe>
      <div className="border-b border-hairline p-2.5">
        <div className="relative flex items-center">
          <Search className="pointer-events-none absolute left-2.5 h-3.5 w-3.5 text-txt-muted" strokeWidth={1.5} />
          <input ref={inputRef} value={q} onChange={(e) => setQ(e.target.value)} placeholder={t("BTC, NVDA, EURUSD, нефть…")} maxLength={40}
            className="w-full rounded-ctl border border-hairline bg-canvas py-2 pl-8 pr-8 text-xs text-txt-primary placeholder:text-txt-muted" />
          {loading ? <Loader2 className="absolute right-2.5 h-3.5 w-3.5 animate-spin text-txt-muted" />
            : q && <button type="button" onClick={() => setQ('')} aria-label={t("Тоза")} className="absolute right-2 p-0.5 text-txt-muted hover:text-txt-primary"><X className="h-3 w-3" /></button>}
        </div>
        <div className="no-scrollbar mt-2 flex items-center gap-1 overflow-x-auto" data-h-scroll>
          {TABS.map((t) => (
            <button key={t} type="button" onClick={() => setTab(t)}
              className={`shrink-0 rounded-pill border px-2 py-0.5 text-[11px] transition-colors ${tab === t ? 'border-emerald bg-emerald/10 text-emerald' : 'border-hairline text-txt-secondary hover:text-txt-primary'}`}>
              {CATEGORY_LABELS[t]}{t === 'featured' ? ' (60)' : ''}
            </button>
          ))}
        </div>
      </div>
      <div className="flex-1 overflow-y-auto">
        {results ? (
          results.length ? results.map((i) => <Row key={i.symbol} i={i} />)
            : !loading && <p className="px-4 py-8 text-center text-xs text-txt-muted">{t("Ҳеҷ чиз ёфт нашуд")}</p>
        ) : (
          <>
            {quick.length > 0 && tab === 'featured' && (
              <>
                <div className="border-b border-hairline bg-canvas px-3 py-1.5 font-mono text-[10px] tracking-wide text-txt-muted">{t("ПИН ВА ОХИРИН")}</div>
                {quick.map((i) => <Row key={`q-${i.symbol}`} i={i} />)}
              </>
            )}
            <div className="border-b border-hairline bg-canvas px-3 py-1.5 font-mono text-[10px] tracking-wide text-txt-muted">{CATEGORY_LABELS[tab].toUpperCase()}</div>
            {featured.map((i) => <Row key={i.symbol} i={i} />)}
          </>
        )}
      </div>
    </div>
  );
}
