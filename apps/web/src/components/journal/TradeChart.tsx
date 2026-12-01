'use client';
/**
 * Чарти шамъӣ (Lightweight Charts 4.2). Хатҳои ENTRY/EXIT/SL/TP ва OHLC пинҳонанд ва
 * ТАНҲО бо зарбаи қасдан (масофа < 6px, вақт < 300ms) зоҳир мешаванд — на ҳангоми скролл ё панорама.
 */
import { useEffect, useRef } from 'react';
import { createChart, CrosshairMode, LineStyle, type IChartApi, type ISeriesApi, type IPriceLine, type UTCTimestamp, type SeriesMarker, type Time } from 'lightweight-charts';
import type { Candle } from '@tj/shared';

export interface ChartTrade { direction: 'BUY' | 'SELL'; entry: number; exit: number | null; sl: number | null; tp: number | null; pnl: number; openedAt: number; closedAt: number | null }
export interface TapInfo { bar: Candle | null; nearMarker: boolean }

export function entryIndex(c: Candle[], ts: number) { let i = -1; for (let k = 0; k < c.length; k++) if (c[k]!.time <= ts) i = k; return i; }

export function TradeChart({ candles, trade, decimals, showLevels, visibleCount, onTap, fitKey, compact = false }: {
  candles: Candle[]; trade: ChartTrade | null; decimals: number; showLevels: boolean; visibleCount?: number;
  onTap?: (t: TapInfo) => void; fitKey?: unknown; compact?: boolean;
}) {
  const box = useRef<HTMLDivElement>(null);
  const chart = useRef<IChartApi | null>(null);
  const series = useRef<ISeriesApi<'Candlestick'> | null>(null);
  const lines = useRef<IPriceLine[]>([]);
  const data = useRef<{ candles: Candle[]; trade: ChartTrade | null }>({ candles, trade });
  data.current = { candles: visibleCount != null ? candles.slice(0, visibleCount) : candles, trade };
  const tapCb = useRef(onTap);
  tapCb.current = onTap;

  useEffect(() => {
    const el = box.current!;
    const c = createChart(el, {
      layout: { background: { color: '#14171D' }, textColor: '#7E8594', fontFamily: 'var(--font-mono), monospace', fontSize: compact ? 9 : 10, attributionLogo: false } as never,
      grid: { vertLines: { color: '#1A1E26' }, horzLines: { color: '#1A1E26' } },
      crosshair: { mode: CrosshairMode.Hidden },
      rightPriceScale: { borderColor: '#22262F', scaleMargins: { top: 0.14, bottom: 0.14 } },
      timeScale: { borderColor: '#22262F', timeVisible: true, secondsVisible: false, rightOffset: 6 },
      handleScroll: { mouseWheel: true, pressedMouseMove: true, horzTouchDrag: true, vertTouchDrag: false },
      handleScale: { axisPressedMouseMove: true, mouseWheel: true, pinch: true },
      width: el.clientWidth, height: el.clientHeight,
    });
    series.current = c.addCandlestickSeries({ upColor: '#3ECF8E', downColor: '#E05A5A', borderUpColor: '#3ECF8E', borderDownColor: '#E05A5A', wickUpColor: '#3ECF8E', wickDownColor: '#E05A5A', priceLineVisible: false });
    chart.current = c;

    let down: { x: number; y: number; t: number } | null = null;
    const pd = (e: PointerEvent) => { down = { x: e.clientX, y: e.clientY, t: performance.now() }; };
    const pu = (e: PointerEvent) => {
      if (!down) return;
      const dist = Math.hypot(e.clientX - down.x, e.clientY - down.y), dur = performance.now() - down.t;
      down = null;
      if (dist >= 6 || dur >= 300 || !tapCb.current) return;
      const x = e.clientX - el.getBoundingClientRect().left;
      const time = c.timeScale().coordinateToTime(x) as number | null;
      const vis = data.current.candles;
      const idx = time == null ? -1 : vis.findIndex((k) => k.time === time);
      const tr = data.current.trade;
      let near = false;
      if (tr && idx >= 0) {
        const ei = entryIndex(vis, tr.openedAt), xi = tr.closedAt ? entryIndex(vis, tr.closedAt) : -1;
        near = Math.abs(idx - ei) <= 4 || (xi >= 0 && Math.abs(idx - xi) <= 4);
      }
      tapCb.current({ bar: idx >= 0 ? vis[idx]! : null, nearMarker: near });
    };
    el.addEventListener('pointerdown', pd, { passive: true });
    el.addEventListener('pointerup', pu, { passive: true });
    const ro = new ResizeObserver(([e]) => { const r = e!.contentRect; if (r.width > 0 && r.height > 0) c.applyOptions({ width: r.width, height: r.height }); });
    ro.observe(el);
    return () => { ro.disconnect(); el.removeEventListener('pointerdown', pd); el.removeEventListener('pointerup', pu); c.remove(); chart.current = null; series.current = null; };
  }, [compact]);

  // Маълумот, маркерҳо ва хатҳо
  useEffect(() => {
    const s = series.current;
    if (!s) return;
    const vis = visibleCount != null ? candles.slice(0, visibleCount) : candles;
    s.applyOptions({ priceFormat: { type: 'price', precision: decimals, minMove: 1 / 10 ** decimals } });
    s.setData(vis.map((k) => ({ time: k.time as UTCTimestamp, open: k.open, high: k.high, low: k.low, close: k.close })));
    lines.current.forEach((l) => { try { s.removePriceLine(l); } catch { /* */ } });
    lines.current = [];
    const markers: SeriesMarker<Time>[] = [];
    if (trade && vis.length) {
      const ei = entryIndex(vis, trade.openedAt);
      const xi = trade.closedAt ? entryIndex(vis, trade.closedAt) : -1;
      const last = vis[vis.length - 1]!.time;
      const step = vis.length > 1 ? last - vis[vis.length - 2]!.time : 60;
      const reachedEntry = ei >= 0 && trade.openedAt < last + step;
      const reachedExit = xi >= 0 && trade.exit != null && trade.closedAt != null && trade.closedAt < last + step;
      const buy = trade.direction === 'BUY';
      if (reachedEntry) markers.push({ time: vis[ei]!.time as UTCTimestamp, position: buy ? 'belowBar' : 'aboveBar', color: buy ? '#3ECF8E' : '#E05A5A', shape: buy ? 'arrowUp' : 'arrowDown', text: trade.direction });
      if (reachedExit && xi !== ei) markers.push({ time: vis[xi]!.time as UTCTimestamp, position: buy ? 'aboveBar' : 'belowBar', color: trade.pnl >= 0 ? '#3ECF8E' : '#E05A5A', shape: 'circle', text: 'EXIT' });
      if (showLevels) {
        const mk = (price: number | null, color: string, title: string, style: LineStyle) => { if (price != null) lines.current.push(s.createPriceLine({ price, color, lineWidth: 1, lineStyle: style, axisLabelVisible: !compact, title })); };
        mk(trade.sl, '#E05A5A', 'SL', LineStyle.Dashed);
        mk(trade.tp, '#3ECF8E', 'TP', LineStyle.Dashed);
        if (reachedEntry) mk(trade.entry, '#ECEEF2', 'ENTRY', LineStyle.Dotted);
        if (reachedExit) mk(trade.exit, trade.pnl >= 0 ? '#3ECF8E' : '#E05A5A', 'EXIT', LineStyle.Dotted);
      }
    }
    markers.sort((a, b) => (a.time as number) - (b.time as number));
    s.setMarkers(markers);
  }, [candles, trade, decimals, showLevels, visibleCount, compact]);

  const empty = candles.length === 0;
  useEffect(() => { requestAnimationFrame(() => chart.current?.timeScale().fitContent()); }, [fitKey, empty]);

  return <div ref={box} className="h-full w-full" data-chart-surface />;
}
