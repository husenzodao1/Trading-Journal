'use client';
/** Экрани 1 — Чарт ва инспектори савдо */
import { t } from '@/lib/i18n';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ChevronLeft, ChevronRight, ScanSearch, Play, Pause, StepForward, RotateCcw, Maximize2, Minimize2, X, CandlestickChart, Plus, Loader2 } from 'lucide-react';
import { TIMEFRAMES, computeGrossPnl, fmtDateShort, fmtMoney, fmtPrice, fmtTime, TF_SECONDS, type Candle, type Timeframe } from '@tj/shared';
import { useApp, todayIso, tradeDayIso, type Trade } from '@/store/app';
import { api } from '@/lib/client/api';
import { track } from '@/lib/client/telemetry';
import { InAppSelect } from '../ui/Popover';
import { TradeChart, entryIndex, type ChartTrade, type TapInfo } from './TradeChart';
import { MetricCards } from './MetricCards';
import { NoteCard } from './NoteCard';
import { SimilarityPopover } from './SimilarityPopover';

interface CandleResp { candles: Candle[]; decimals: number; timeframe: Timeframe; source: string }

function useCandles(symbol: string, tf: Timeframe, trade: Trade | null, tz?: string) {
  const [state, setState] = useState<{ data: CandleResp | null; loading: boolean; error: string | null }>({ data: null, loading: true, error: null });
  const live = !trade || trade.status === 'OPEN' || tradeDayIso(trade, tz) === todayIso(tz);
  const key = `${symbol}|${tf}|${trade?.id ?? 'live'}|${trade?.closed_at ?? ''}`;
  useEffect(() => {
    let alive = true;
    const load = async (silent = false) => {
      if (!silent) setState((s) => ({ ...s, loading: true, error: null }));
      try {
        let q = `/api/market/candles?symbol=${encodeURIComponent(symbol)}&tf=${tf}&limit=400`;
        if (trade) {
          const sec = TF_SECONDS[tf];
          const o = Math.floor(Date.parse(trade.opened_at) / 1000), c = trade.closed_at ? Math.floor(Date.parse(trade.closed_at) / 1000) : o;
          const from = o - sec * 60, to = live ? Math.floor(Date.now() / 1000) : c + sec * 30;
          q += `&from=${from}&to=${to}`;
        }
        const r = await api<CandleResp>(q);
        if (alive) setState({ data: r, loading: false, error: null });
      } catch (e) { if (alive && !silent) setState({ data: null, loading: false, error: (e as Error).message }); }
    };
    void load();
    const iv = live ? setInterval(() => void load(true), 30_000) : null;
    return () => { alive = false; if (iv) clearInterval(iv); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  return state;
}

export function JournalView() {
  const s = useApp();
  const tz = s.profile?.timezone;
  const pairTrades = useMemo(() => s.trades.filter((t) => t.pair === s.activePair), [s.trades, s.activePair]);
  const trade = pairTrades.find((t) => t.id === s.selectedTradeId) ?? null;
  const inst = s.instrument(s.activePair);
  const { data, loading, error } = useCandles(s.activePair, s.timeframe, trade, tz);
  const candles = useMemo(() => data?.candles ?? [], [data]);
  const decimals = data?.decimals ?? inst?.decimals ?? 2;

  const [showLevels, setShowLevels] = useState(false);
  const [pill, setPill] = useState<{ bar: Candle | null; levels: boolean } | null>(null);
  const [replay, setReplay] = useState<{ active: boolean; playing: boolean; count: number; speed: 1 | 2 }>({ active: false, playing: false, count: 0, speed: 1 });
  const timer = useRef<ReturnType<typeof setInterval> | null>(null);

  useEffect(() => { setShowLevels(false); setPill(null); setReplay({ active: false, playing: false, count: 0, speed: 1 }); }, [trade?.id, s.activePair]);

  const chartTrade: ChartTrade | null = useMemo(() => trade && {
    direction: trade.direction, entry: trade.entry_price, exit: trade.exit_price, sl: trade.sl, tp: trade.tp, pnl: trade.pnl,
    openedAt: Math.floor(Date.parse(trade.opened_at) / 1000), closedAt: trade.closed_at ? Math.floor(Date.parse(trade.closed_at) / 1000) : null,
  }, [trade]);

  // ---- Replay ----
  const stop = useCallback(() => { if (timer.current) clearInterval(timer.current); timer.current = null; }, []);
  useEffect(() => stop, [stop]);
  useEffect(() => {
    stop();
    if (!replay.active || !replay.playing) return;
    timer.current = setInterval(() => setReplay((r) => (r.count >= candles.length ? { ...r, playing: false } : { ...r, count: r.count + 1 })), 600 / replay.speed);
    return stop;
  }, [replay.active, replay.playing, replay.speed, candles.length, stop]);
  const startReplay = () => {
    if (!chartTrade || !candles.length) return;
    if (replay.active) { setReplay((r) => ({ ...r, playing: !r.playing })); return; }
    const ei = entryIndex(candles, chartTrade.openedAt);
    setReplay({ active: true, playing: true, count: Math.max(5, ei - 10), speed: 1 });
    track('chart_replay', { pair: s.activePair, trade_id: trade?.id });
  };
  const replayPnl = useMemo(() => {
    if (!replay.active || !trade || !inst || !chartTrade) return null;
    const vis = candles.slice(0, replay.count);
    const last = vis[vis.length - 1];
    if (!last || last.time < chartTrade.openedAt) return 0;
    if (chartTrade.closedAt && last.time >= chartTrade.closedAt) return trade.pnl;
    return computeGrossPnl({ symbol: inst.symbol, asset_class: inst.asset_class, contract_size: Number(inst.contract_size), direction: trade.direction, entry: trade.entry_price, exit: last.close, lot: trade.lot, leverage: trade.leverage });
  }, [replay, candles, trade, inst, chartTrade]);

  const livePnl = useMemo(() => {
    if (!trade || trade.status !== 'OPEN' || !inst || !candles.length) return null;
    return computeGrossPnl({ symbol: inst.symbol, asset_class: inst.asset_class, contract_size: Number(inst.contract_size), direction: trade.direction, entry: trade.entry_price, exit: candles[candles.length - 1]!.close, lot: trade.lot, leverage: trade.leverage });
  }, [trade, inst, candles]);

  const onTap = (t: TapInfo) => {
    if (t.nearMarker) setShowLevels(true);
    setPill({ bar: t.bar, levels: t.nearMarker || showLevels });
  };
  const toggleLevels = () => { if (showLevels) { setShowLevels(false); setPill(null); } else { setShowLevels(true); setPill({ bar: null, levels: true }); } };
  const nav = (d: number) => {
    if (pairTrades.length <= 1 || !trade) return;
    const i = pairTrades.findIndex((t) => t.id === trade.id);
    s.selectTrade(pairTrades[(i + d + pairTrades.length) % pairTrades.length]!.id);
  };
  const fs = s.chartFullscreen;

  const chartCard = (
    <div className={fs ? 'flex flex-1 flex-col' : 'mx-3 mb-3 shrink-0 overflow-hidden rounded-card border border-hairline bg-surface sm:mx-4'}>
      <div className={`relative w-full bg-surface ${fs ? 'flex-1' : 'h-[230px] lg:h-[280px]'}`}>
        {candles.length > 0 && <TradeChart candles={candles} trade={chartTrade} decimals={decimals} showLevels={showLevels} visibleCount={replay.active ? replay.count : undefined} onTap={onTap} fitKey={`${trade?.id}-${s.timeframe}-${fs}`} />}
        {loading && !candles.length && <div className="absolute inset-0 flex items-center justify-center"><Loader2 className="h-5 w-5 animate-spin text-txt-muted" /></div>}
        {loading && candles.length > 0 && <div className="absolute bottom-8 left-3 z-20 flex items-center gap-1.5 rounded-pill border border-hairline bg-canvas/90 px-2 py-1"><Loader2 className="h-3 w-3 animate-spin text-emerald" /></div>}
        {!loading && !candles.length && <div className="absolute inset-0 flex items-center justify-center px-6 text-center text-xs text-txt-muted">{error ?? t("Барои ин давра шамъ нест")}</div>}
        <button type="button" onClick={() => s.set({ chartFullscreen: !fs })} title={fs ? t("Хурд кардан") : t("Калон кардан")} aria-label={fs ? t("Хурд кардан") : t("Калон кардан")}
          className="absolute right-2.5 top-2 z-20 p-1.5 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90">
          {fs ? <Minimize2 className="h-4 w-4" strokeWidth={1.5} /> : <Maximize2 className="h-4 w-4" strokeWidth={1.5} />}
        </button>
        {pill && (pill.bar || (pill.levels && trade)) && (
          <div className="animate-pop absolute left-2.5 top-2.5 z-20 max-w-[calc(100%-52px)] rounded-ctl border border-hairline bg-canvas/95 px-3 py-2 font-mono text-[10px]">
            <div className="mb-1 flex items-center justify-between gap-4">
              <span className="font-sans text-[10px] font-medium text-emerald">{pill.bar ? `${pill.levels && trade ? trade.direction : t('Шамъ')} ${fmtTime(pill.bar.time * 1000, tz)}` : t("Сатҳҳои савдо")}</span>
              <button type="button" onClick={() => { setPill(null); setShowLevels(false); }} aria-label={t("Пӯшидан")} className="p-0.5 text-txt-secondary hover:text-txt-primary"><X className="h-3.5 w-3.5" strokeWidth={1.5} /></button>
            </div>
            <div className="num flex flex-wrap items-center gap-x-3 gap-y-1 text-txt-secondary">
              {pill.bar && <>
                <span>O <b className="font-medium text-txt-primary">{pill.bar.open.toFixed(decimals)}</b></span>
                <span>H <b className="font-medium text-txt-primary">{pill.bar.high.toFixed(decimals)}</b></span>
                <span>L <b className="font-medium text-txt-primary">{pill.bar.low.toFixed(decimals)}</b></span>
                <span>C <b className={`font-medium ${pill.bar.close >= pill.bar.open ? 'text-emerald' : 'text-danger'}`}>{pill.bar.close.toFixed(decimals)}</b></span>
              </>}
              {(pill.levels || showLevels) && trade && <>
                <span>EN <b className="font-medium text-txt-primary">{fmtPrice(trade.entry_price, decimals)}</b></span>
                <span>EX <b className={`font-medium ${trade.pnl >= 0 ? 'text-emerald' : 'text-danger'}`}>{fmtPrice(trade.exit_price, decimals)}</b></span>
                <span>SL <b className="font-medium text-danger">{fmtPrice(trade.sl, decimals)}</b></span>
                <span>TP <b className="font-medium text-emerald">{fmtPrice(trade.tp, decimals)}</b></span>
              </>}
            </div>
          </div>
        )}
        {s.similarityOpen && trade && <SimilarityPopover trade={trade} timeframe={s.timeframe} />}
      </div>
    </div>
  );

  // ---- Ҳолати холӣ: ҳанӯз сабт нест, вале чарти зинда дастрас ----
  if (!trade) {
    return (
      <main className="flex min-w-0 flex-1 flex-col overflow-y-auto bg-canvas">
        <section className={fs ? 'fixed inset-0 z-[60] flex flex-col bg-canvas' : 'flex flex-col'}>
          <div className="flex shrink-0 items-center justify-between gap-2 border-b border-hairline bg-surface px-3 py-2 sm:px-4">
            <span className="font-mono text-[11px] text-txt-secondary">{inst?.display_name ?? s.activePair}</span>
            <InAppSelect<Timeframe> id="tf" value={s.timeframe} align="right" onChange={(v) => s.set({ timeframe: v })} options={TIMEFRAMES.map((t) => ({ value: t, label: t }))} buttonClass="px-2 py-0.5 text-[11px] text-emerald" />
          </div>
          <div className="pt-3" />
          {chartCard}
        </section>
        <div className="animate-view mx-3 mb-4 flex flex-col items-center justify-center rounded-card border border-hairline bg-surface p-8 text-center sm:mx-4">
          <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-card border border-hairline bg-canvas text-txt-secondary"><CandlestickChart className="h-6 w-6" strokeWidth={1.5} /></div>
          <h2 className="mb-1 text-sm font-semibold text-txt-primary">{t("Барои ин асбоб ҳанӯз сабт нест")}</h2>
          <p className="mb-5 max-w-xs text-xs text-txt-secondary">{t("Аввалин савдои худро илова кунед, то омор ва таҳлил фаъол шаванд.")}</p>
          <button type="button" onClick={() => s.set({ newTradeOpen: true })} className="flex items-center gap-1.5 rounded-ctl bg-emerald px-4 py-2 text-xs font-semibold text-canvas transition-colors hover:bg-emerald-hover active:scale-95">
            <Plus className="h-3.5 w-3.5" strokeWidth={2.25} /><span>{t("Сабти аввал")}</span>
          </button>
        </div>
      </main>
    );
  }

  return (
    <main className="flex min-w-0 flex-1 flex-col overflow-y-auto bg-canvas xl:flex-row xl:overflow-hidden">
      <section className={fs ? 'fixed inset-0 z-[60] flex flex-col bg-canvas' : 'flex min-w-0 flex-1 flex-col xl:overflow-y-auto'}>
        {/* Рахи идоракунӣ */}
        <div className="flex shrink-0 items-center justify-between gap-2 border-b border-hairline bg-surface px-3 py-2 sm:px-4">
          <div className="flex shrink-0 items-center gap-1">
            <button type="button" onClick={() => nav(1)} title={t("Пешина")} aria-label={t("Пешина")} className="p-1 text-txt-secondary hover:text-txt-primary active:scale-90"><ChevronLeft className="h-4 w-4" strokeWidth={1.5} /></button>
            <div className="flex min-w-[92px] flex-col items-center justify-center px-1 leading-tight">
              <div className="flex items-center gap-1.5">
                <span className={`font-mono text-[11px] font-semibold ${trade.direction === 'BUY' ? 'text-emerald' : 'text-danger'}`}>{trade.direction}</span>
                <span className="num font-mono text-[11px] text-txt-primary">{fmtTime(trade.opened_at, tz)}</span>
              </div>
              <span className="num mt-0.5 whitespace-nowrap font-mono text-[10px] text-txt-secondary">{fmtDateShort(trade.opened_at, tz)}</span>
            </div>
            <button type="button" onClick={() => nav(-1)} title={t("Баъдина")} aria-label={t("Баъдина")} className="p-1 text-txt-secondary hover:text-txt-primary active:scale-90"><ChevronRight className="h-4 w-4" strokeWidth={1.5} /></button>
          </div>
          <div className="flex shrink-0 items-center gap-2 sm:gap-3">
            <InAppSelect<Timeframe> id="tf" value={s.timeframe} align="right" onChange={(v) => s.set({ timeframe: v })} options={TIMEFRAMES.map((t) => ({ value: t, label: t }))} buttonClass="px-2 py-0.5 text-[11px] text-emerald" />
            <button type="button" onClick={() => s.set({ similarityOpen: !s.similarityOpen })} title={t("Монандӣ")} aria-label={t("Монандӣ")} className={`p-1 transition-colors active:scale-90 ${s.similarityOpen ? 'text-emerald' : 'text-txt-secondary hover:text-emerald'}`}><ScanSearch className="h-4 w-4" strokeWidth={1.5} /></button>
            <div className="flex items-center gap-1.5">
              {replay.active && (
                <div className="animate-pop flex items-center gap-1.5 border-r border-hairline pr-1.5">
                  <span className={`num mr-0.5 font-mono text-[11px] font-semibold ${replayPnl == null || replayPnl === 0 ? 'text-txt-secondary' : replayPnl > 0 ? 'text-emerald' : 'text-danger'}`}>{fmtMoney(replayPnl ?? 0, true)}</span>
                  <button type="button" onClick={() => setReplay((r) => ({ ...r, playing: false, count: Math.min(candles.length, r.count + 1) }))} title={t("Қадам")} aria-label={t("Қадам")} className="p-1 text-txt-secondary hover:text-txt-primary active:scale-90"><StepForward className="h-3.5 w-3.5" strokeWidth={1.5} /></button>
                  <button type="button" onClick={() => setReplay((r) => ({ ...r, speed: r.speed === 1 ? 2 : 1 }))} title={t("Суръат")} className="px-0.5 font-mono text-[11px] text-txt-secondary hover:text-txt-primary">{replay.speed}x</button>
                  <button type="button" onClick={() => setReplay({ active: false, playing: false, count: 0, speed: 1 })} title={t("Аз нав")} aria-label={t("Аз нав")} className="p-1 text-txt-secondary hover:text-txt-primary active:scale-90"><RotateCcw className="h-3.5 w-3.5" strokeWidth={1.5} /></button>
                </div>
              )}
              <button type="button" onClick={startReplay} title={t("Такрор")} aria-label={t("Такрор")} className="p-1 text-emerald transition-colors hover:text-emerald-hover active:scale-90">
                {replay.playing ? <Pause className="h-4 w-4" strokeWidth={1.75} /> : <Play className="h-4 w-4" strokeWidth={1.75} />}
              </button>
            </div>
          </div>
        </div>
        {!fs && <MetricCards t={trade} decimals={decimals} onToggleLevels={toggleLevels} livePnl={livePnl} />}
        {fs && <div className="pt-0" />}
        {chartCard}
      </section>
      {!fs && (
        <aside className="w-full shrink-0 pb-4 xl:h-full xl:w-[370px] xl:overflow-y-auto xl:py-3 xl:pr-4">
          <NoteCard trade={trade} />
        </aside>
      )}
    </main>
  );
}
