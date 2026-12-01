import { describe, it, expect } from 'vitest';
import { candleFeatures, cosine, dtwSimilarity, combinedScore, windowEndingAt, SIM_DIMS, aggregateCandles, bestAvailableTf, type Candle } from '../src';

const mk = (closes: number[], t0 = 1000): Candle[] => closes.map((c, i) => ({ time: t0 + i * 60, open: i ? closes[i - 1]! : c, high: c + 1, low: c - 1, close: c }));

describe('монандии чарт', () => {
  const a = mk([10, 11, 12, 13, 12, 13, 14, 15, 16, 15, 16, 17, 18, 19, 18, 20]);
  it('64 хусусият, L2 = 1', () => {
    const f = candleFeatures(a)!;
    expect(f).toHaveLength(SIM_DIMS);
    expect(Math.sqrt(f.reduce((s, x) => s + x * x, 0))).toBeCloseTo(1, 6);
  });
  it('шакли миқёсшуда ≈ якхела', () => {
    const b = mk([10, 11, 12, 13, 12, 13, 14, 15, 16, 15, 16, 17, 18, 19, 18, 20].map((x) => x * 1 + 1000));
    expect(cosine(candleFeatures(a)!, candleFeatures(b)!)).toBeGreaterThan(0.99);
    expect(dtwSimilarity(a, b)).toBeGreaterThan(0.99);
  });
  it('тренди муқобил паст', () => {
    const c = mk([20, 19, 18, 17, 18, 17, 16, 15, 14, 15, 14, 13, 12, 11, 12, 10]);
    expect(cosine(candleFeatures(a)!, candleFeatures(c)!)).toBeLessThan(0);
    expect(combinedScore(-0.5, 0.2)).toBeGreaterThanOrEqual(1);
    expect(combinedScore(1, 1)).toBe(99);
  });
  it('равзанаи то opened_at', () => {
    const w = windowEndingAt(a, 1000 + 5 * 60, 16);
    expect(w).toHaveLength(6);
    expect(w[w.length - 1]!.time).toBe(1300);
  });
  it('H4 аз H1', () => {
    const h1 = Array.from({ length: 8 }, (_, i) => ({ time: i * 3600, open: i, high: i + 2, low: i - 1, close: i + 1, volume: 1 }));
    const h4 = aggregateCandles(h1, 14400);
    expect(h4).toHaveLength(2);
    expect(h4[0]).toEqual({ time: 0, open: 0, high: 5, low: -1, close: 4, volume: 4 });
  });
  it('таймфрейми дастрас барои савдои кӯҳна', () => {
    expect(bestAvailableTf('M15', 10)).toBe('M15');
    expect(bestAvailableTf('M15', 100)).toBe('H1');
    expect(bestAvailableTf('M1', 1000)).toBe('D1');
  });
});
