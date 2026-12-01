/** Таймфреймҳо ва мувофиқати онҳо бо OKX / Gate.io / Yahoo */
export const TIMEFRAMES = ['M1', 'M5', 'M15', 'M30', 'H1', 'H4', 'D1'] as const;
export type Timeframe = (typeof TIMEFRAMES)[number];

export const TF_SECONDS: Record<Timeframe, number> = { M1: 60, M5: 300, M15: 900, M30: 1800, H1: 3600, H4: 14400, D1: 86400 };
export const OKX_BAR: Record<Timeframe, string> = { M1: '1m', M5: '5m', M15: '15m', M30: '30m', H1: '1H', H4: '4H', D1: '1Dutc' };
export const GATE_INTERVAL: Record<Timeframe, string> = { M1: '1m', M5: '5m', M15: '15m', M30: '30m', H1: '1h', H4: '4h', D1: '1d' };
/** H4 дар Yahoo нест — аз 60m ҷамъ карда мешавад */
export const YAHOO_INTERVAL: Record<Timeframe, string> = { M1: '1m', M5: '5m', M15: '15m', M30: '30m', H1: '60m', H4: '60m', D1: '1d' };
/** Ҳадди амиқии таърихи Yahoo (рӯз) барои ҳар интервал */
export const YAHOO_MAX_DAYS: Record<Timeframe, number> = { M1: 7, M5: 59, M15: 59, M30: 59, H1: 729, H4: 729, D1: 36500 };
/** Ҳар чанд сония нӯги кэш нав карда шавад (15–60с) */
export const TIP_REFRESH_SEC: Record<Timeframe, number> = { M1: 15, M5: 20, M15: 30, M30: 40, H1: 60, H4: 60, D1: 60 };

export function isTimeframe(x: unknown): x is Timeframe {
  return typeof x === 'string' && (TIMEFRAMES as readonly string[]).includes(x);
}

/** Барои савдои кӯҳна таймфрейми дастрасро интихоб мекунад */
export function bestAvailableTf(requested: Timeframe, ageDays: number): Timeframe {
  const order: Timeframe[] = ['M1', 'M5', 'M15', 'M30', 'H1', 'H4', 'D1'];
  for (let i = order.indexOf(requested); i < order.length; i++) {
    const tf = order[i]!;
    if (ageDays <= YAHOO_MAX_DAYS[tf]) return tf;
  }
  return 'D1';
}

/** Ҷамъ кардани шамъҳои H1 ба H4 (детерминистӣ, марзҳои UTC 00/04/08/...) */
export function aggregateCandles<T extends { time: number; open: number; high: number; low: number; close: number; volume?: number }>(c: T[], bucketSec: number) {
  const out: Array<{ time: number; open: number; high: number; low: number; close: number; volume: number }> = [];
  for (const x of [...c].sort((a, b) => a.time - b.time)) {
    const b = Math.floor(x.time / bucketSec) * bucketSec;
    const last = out[out.length - 1];
    if (last && last.time === b) {
      last.high = Math.max(last.high, x.high); last.low = Math.min(last.low, x.low);
      last.close = x.close; last.volume += x.volume ?? 0;
    } else out.push({ time: b, open: x.open, high: x.high, low: x.low, close: x.close, volume: x.volume ?? 0 });
  }
  return out;
}
