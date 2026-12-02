/**
 * Server-side chart "eyes" for the AI: candles → SVG → PNG (resvg), plus a numeric
 * market structure summary (trend, swings, ATR, EMA, range) so the model both SEES
 * the chart and gets exact levels.
 */
import 'server-only';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import type { Candle } from '@tj/shared';

export interface Level { price: number; label: string; color: string; dashed?: boolean }

let fontPath: string | null | undefined;
function font(): string | null {
  if (fontPath !== undefined) return fontPath;
  const p = join(process.cwd(), 'assets/fonts/jetbrains_mono_400.ttf');
  try { readFileSync(p, { flag: 'r' }); fontPath = p; } catch { fontPath = null; }
  return fontPath;
}

const fmt = (v: number, d: number) => v.toFixed(d);
const esc = (s: string) => s.replace(/[<>&"]/g, (c) => ({ '<': '&lt;', '>': '&gt;', '&': '&amp;', '"': '&quot;' })[c]!);

export function chartSvg(candles: Candle[], o: { title: string; decimals: number; levels?: Level[]; w?: number; h?: number; ema?: boolean }) {
  const W = o.w ?? 1100, H = o.h ?? 600, axis = 92, top = 34, bottom = 26;
  const pw = W - axis, ph = H - top - bottom;
  const data = candles.slice(-160);
  let lo = Math.min(...data.map((c) => c.low)), hi = Math.max(...data.map((c) => c.high));
  for (const l of o.levels ?? []) { lo = Math.min(lo, l.price); hi = Math.max(hi, l.price); }
  const pad = (hi - lo || hi * 0.001) * 0.06; lo -= pad; hi += pad;
  const y = (p: number) => top + ph * (1 - (p - lo) / (hi - lo));
  const bw = pw / data.length;
  const x = (i: number) => i * bw + bw / 2;
  const parts: string[] = [];
  parts.push(`<rect width="${W}" height="${H}" fill="#0D0F13"/>`);
  for (let k = 0; k <= 6; k++) {
    const p = lo + ((hi - lo) * k) / 6, yy = y(p);
    parts.push(`<line x1="0" y1="${yy}" x2="${pw}" y2="${yy}" stroke="#1A1E26"/>`);
    parts.push(`<text x="${pw + 6}" y="${yy + 4}" font-size="12" fill="#7E8594">${fmt(p, o.decimals)}</text>`);
  }
  const step = Math.max(1, Math.round(data.length / 6));
  for (let i = step >> 1; i < data.length; i += step) {
    const d = new Date(data[i]!.time * 1000);
    const lab = `${String(d.getUTCDate()).padStart(2, '0')}.${String(d.getUTCMonth() + 1).padStart(2, '0')} ${String(d.getUTCHours()).padStart(2, '0')}:${String(d.getUTCMinutes()).padStart(2, '0')}`;
    parts.push(`<text x="${x(i) - 34}" y="${H - 8}" font-size="11" fill="#7E8594">${lab}</text>`);
  }
  data.forEach((c, i) => {
    const col = c.close >= c.open ? '#3ECF8E' : '#E05A5A';
    parts.push(`<line x1="${x(i)}" y1="${y(c.high)}" x2="${x(i)}" y2="${y(c.low)}" stroke="${col}" stroke-width="1"/>`);
    const t = y(Math.max(c.open, c.close)), b = y(Math.min(c.open, c.close));
    parts.push(`<rect x="${x(i) - bw * 0.32}" y="${t}" width="${Math.max(1, bw * 0.64)}" height="${Math.max(1, b - t)}" fill="${col}"/>`);
  });
  if (o.ema !== false && data.length > 50) {
    for (const [n, col] of [[20, '#D4A359'], [50, '#6E8BFF']] as const) {
      const e = emaSeries(data.map((c) => c.close), n);
      const pts = e.map((v, i) => (v == null ? null : `${x(i).toFixed(1)},${y(v).toFixed(1)}`)).filter(Boolean).join(' ');
      parts.push(`<polyline points="${pts}" fill="none" stroke="${col}" stroke-width="1.4" opacity="0.85"/>`);
    }
  }
  for (const l of o.levels ?? []) {
    const yy = y(l.price);
    parts.push(`<line x1="0" y1="${yy}" x2="${pw}" y2="${yy}" stroke="${l.color}" stroke-width="1.3" ${l.dashed ? 'stroke-dasharray="7 5"' : ''}/>`);
    parts.push(`<rect x="${pw - 190}" y="${yy - 16}" width="186" height="15" fill="${l.color}"/>`);
    parts.push(`<text x="${pw - 186}" y="${yy - 4}" font-size="12" fill="#0D0F13">${esc(l.label)} ${fmt(l.price, o.decimals)}</text>`);
  }
  const last = data[data.length - 1]!;
  parts.push(`<rect x="${pw}" y="${y(last.close) - 9}" width="${axis}" height="18" fill="${last.close >= last.open ? '#3ECF8E' : '#E05A5A'}"/>`);
  parts.push(`<text x="${pw + 6}" y="${y(last.close) + 4}" font-size="12" fill="#0D0F13">${fmt(last.close, o.decimals)}</text>`);
  parts.push(`<text x="10" y="22" font-size="15" fill="#ECEEF2">${esc(o.title)}  ·  EMA20 (amber) · EMA50 (blue) · UTC</text>`);
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" font-family="JetBrains Mono">${parts.join('')}</svg>`;
}

/** PNG data URL (null if the native renderer is unavailable) */
export async function chartPng(candles: Candle[], o: Parameters<typeof chartSvg>[1]): Promise<string | null> {
  if (candles.length < 5) return null;
  try {
    const { Resvg } = await import('@resvg/resvg-js');
    const f = font();
    const r = new Resvg(chartSvg(candles, o), { font: f ? { fontFiles: [f], defaultFontFamily: 'JetBrains Mono', loadSystemFonts: false } : { loadSystemFonts: true } });
    return `data:image/png;base64,${Buffer.from(r.render().asPng()).toString('base64')}`;
  } catch (e) { console.warn('[chartPng]', (e as Error).message); return null; }
}

export function emaSeries(v: number[], n: number): Array<number | null> {
  const k = 2 / (n + 1); const out: Array<number | null> = []; let e: number | null = null;
  v.forEach((x, i) => { if (i < n - 1) { out.push(null); return; } if (e == null) e = v.slice(0, n).reduce((a, b) => a + b, 0) / n; else e = x * k + e * (1 - k); out.push(e); });
  return out;
}

/** Market structure summary from candles (numbers the model can quote) */
export function structure(candles: Candle[], decimals: number) {
  const c = candles.slice(-200);
  if (c.length < 20) return null;
  const closes = c.map((x) => x.close);
  const atr = c.slice(-14).reduce((s, x, i, a) => s + Math.max(x.high - x.low, Math.abs(x.high - (a[i - 1]?.close ?? x.open)), Math.abs(x.low - (a[i - 1]?.close ?? x.open))), 0) / 14;
  const e20 = emaSeries(closes, 20).at(-1) ?? null, e50 = emaSeries(closes, 50).at(-1) ?? null;
  const swingsH: number[] = [], swingsL: number[] = [];
  for (let i = 2; i < c.length - 2; i++) {
    if (c[i]!.high > c[i - 1]!.high && c[i]!.high > c[i - 2]!.high && c[i]!.high >= c[i + 1]!.high && c[i]!.high >= c[i + 2]!.high) swingsH.push(c[i]!.high);
    if (c[i]!.low < c[i - 1]!.low && c[i]!.low < c[i - 2]!.low && c[i]!.low <= c[i + 1]!.low && c[i]!.low <= c[i + 2]!.low) swingsL.push(c[i]!.low);
  }
  const lh = swingsH.slice(-3), ll = swingsL.slice(-3);
  const hh = lh.length >= 2 && lh[lh.length - 1]! > lh[lh.length - 2]!;
  const hl = ll.length >= 2 && ll[ll.length - 1]! > ll[ll.length - 2]!;
  const trend = hh && hl ? 'uptrend (HH+HL)' : !hh && !hl && lh.length >= 2 && ll.length >= 2 ? 'downtrend (LH+LL)' : 'range / transition';
  const r = (v: number | null) => (v == null ? null : Number(v.toFixed(decimals)));
  const last = c[c.length - 1]!;
  return {
    last: r(last.close), trend, atr14: r(atr), ema20: r(e20), ema50: r(e50),
    price_vs_ema: e20 && e50 ? (last.close > e20 && e20 > e50 ? 'above both, EMAs bullish' : last.close < e20 && e20 < e50 ? 'below both, EMAs bearish' : 'mixed') : null,
    recent_swing_highs: lh.map(r), recent_swing_lows: ll.map(r),
    range_high: r(Math.max(...c.slice(-60).map((x) => x.high))), range_low: r(Math.min(...c.slice(-60).map((x) => x.low))),
    change_pct_window: Number((((last.close - c[0]!.close) / c[0]!.close) * 100).toFixed(2)),
  };
}
