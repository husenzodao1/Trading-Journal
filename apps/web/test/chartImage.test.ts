import { describe, expect, it } from 'vitest';
import { writeFileSync } from 'node:fs';
import { chartPng, structure } from '@/lib/ai/chartImage';

const candles = Array.from({ length: 200 }, (_, i) => {
  const o = 3600 + Math.sin(i / 9) * 20 + i * 0.3; const c = o + (i % 3 ? 2 : -3);
  return { time: 1_796_000_000 + i * 900, open: o, high: Math.max(o, c) + 2, low: Math.min(o, c) - 2, close: c };
});

describe('AI chart eyes', () => {
  it('renders a PNG with levels and computes structure', async () => {
    const png = await chartPng(candles, { title: 'XAUUSD M15', decimals: 2, levels: [{ price: 3650, label: 'TP', color: '#3ECF8E', dashed: true }, { price: 3610, label: 'SL', color: '#E05A5A', dashed: true }] });
    expect(png?.startsWith('data:image/png;base64,')).toBe(true);
    if (process.env.CHART_OUT) writeFileSync(process.env.CHART_OUT, Buffer.from(png!.split(',')[1]!, 'base64'));
    const s = structure(candles, 2)!;
    expect(s.atr14).toBeGreaterThan(0);
    expect(['uptrend (HH+HL)', 'downtrend (LH+LL)', 'range / transition']).toContain(s.trend);
  });
});
