/**
 * Муҳаррики монандии чарт: 16 шамъ → 64 хусусияти ATR-нормализатсияшуда
 * (body, upperWick, lowerWick, stepReturn) → L2 → косинус + DTW.
 */
export interface Candle { time: number; open: number; high: number; low: number; close: number; volume?: number }

export const SIM_WINDOW = 16;
export const SIM_DIMS = SIM_WINDOW * 4;

export function atr(c: Candle[]): number {
  if (!c.length) return 0;
  let sum = 0;
  for (let i = 0; i < c.length; i++) {
    const cur = c[i]!;
    const prevClose = i > 0 ? c[i - 1]!.close : cur.open;
    sum += Math.max(cur.high - cur.low, Math.abs(cur.high - prevClose), Math.abs(cur.low - prevClose));
  }
  return sum / c.length;
}

/** Охирин 16 шамъ то `openedAtSec` (дохил) */
export function windowEndingAt(candles: Candle[], openedAtSec: number, size = SIM_WINDOW): Candle[] {
  const sorted = [...candles].sort((a, b) => a.time - b.time);
  let end = -1;
  for (let i = 0; i < sorted.length; i++) if (sorted[i]!.time <= openedAtSec) end = i;
  if (end < 0) return [];
  return sorted.slice(Math.max(0, end - size + 1), end + 1);
}

export function l2normalize(v: number[]): number[] {
  const n = Math.sqrt(v.reduce((s, x) => s + x * x, 0));
  return n > 0 ? v.map((x) => x / n) : v.map(() => 0);
}

export function candleFeatures(window: Candle[]): number[] | null {
  if (window.length < 4) return null;
  const a = atr(window) || 1e-9;
  const feats: number[] = [];
  const pad = SIM_WINDOW - window.length;
  for (let i = 0; i < pad; i++) feats.push(0, 0, 0, 0);
  for (let i = 0; i < window.length; i++) {
    const c = window[i]!;
    const prev = i > 0 ? window[i - 1]!.close : c.open;
    feats.push(
      (c.close - c.open) / a,
      (c.high - Math.max(c.open, c.close)) / a,
      (Math.min(c.open, c.close) - c.low) / a,
      (c.close - prev) / a,
    );
  }
  const clipped = feats.map((x) => (isFinite(x) ? Math.max(-10, Math.min(10, x)) : 0));
  return l2normalize(clipped);
}

export function cosine(a: number[], b: number[]): number {
  let dot = 0, na = 0, nb = 0;
  for (let i = 0; i < Math.min(a.length, b.length); i++) { dot += a[i]! * b[i]!; na += a[i]! ** 2; nb += b[i]! ** 2; }
  return na > 0 && nb > 0 ? dot / Math.sqrt(na * nb) : 0;
}

function zscore(xs: number[]): number[] {
  const m = xs.reduce((s, x) => s + x, 0) / (xs.length || 1);
  const sd = Math.sqrt(xs.reduce((s, x) => s + (x - m) ** 2, 0) / (xs.length || 1)) || 1;
  return xs.map((x) => (x - m) / sd);
}

/** Масофаи DTW байни ду қатори нархҳои бастан (z-score) */
export function dtwDistance(a: number[], b: number[]): number {
  const x = zscore(a), y = zscore(b);
  const n = x.length, m = y.length;
  if (!n || !m) return Infinity;
  const D: number[][] = Array.from({ length: n + 1 }, () => new Array<number>(m + 1).fill(Infinity));
  D[0]![0] = 0;
  for (let i = 1; i <= n; i++)
    for (let j = 1; j <= m; j++) {
      const cost = Math.abs(x[i - 1]! - y[j - 1]!);
      D[i]![j] = cost + Math.min(D[i - 1]![j]!, D[i]![j - 1]!, D[i - 1]![j - 1]!);
    }
  return D[n]![m]! / (n + m);
}

export function dtwSimilarity(a: Candle[], b: Candle[]): number {
  const d = dtwDistance(a.map((c) => c.close), b.map((c) => c.close));
  return isFinite(d) ? 1 / (1 + d) : 0;
}

/** Холи ниҳоӣ: 0.6 × косинус + 0.4 × DTW → 1..99% */
export function combinedScore(cos: number, dtwSim: number): number {
  const s = 0.6 * Math.max(0, cos) + 0.4 * dtwSim;
  return Math.max(1, Math.min(99, Math.round(s * 100)));
}
