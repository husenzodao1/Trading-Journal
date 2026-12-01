/**
 * Bybit V5 — ТАНҲО category=linear (фючерсҳои perpetual). Бе калид, бе ҳисоб.
 * Эзоҳ: Bybit аз баъзе минтақаҳо (масалан ИМА) дастрас нест — бинобар ин
 * функсияҳои Vercel дар минтақаи fra1 кор мекунанд ва хости захиравӣ ҳаст.
 */
import { fetchJson } from './fetch';
import type { BybitLinearInfo, Candle } from '@tj/shared';

const HOSTS = ['https://api.bybit.com', 'https://api.bytick.com'];

interface BybitResp<T> { retCode: number; retMsg: string; result: T }

async function bybit<T>(path: string): Promise<T> {
  let lastErr: unknown;
  for (const h of HOSTS) {
    try {
      const r = await fetchJson<BybitResp<T>>(`${h}${path}`, { timeoutMs: 7000 });
      if (r.retCode !== 0) throw new Error(`Bybit ${r.retCode}: ${r.retMsg}`);
      return r.result;
    } catch (e) { lastErr = e; }
  }
  throw lastErr instanceof Error ? lastErr : new Error('Bybit unreachable');
}

let instrumentsCache: { at: number; list: BybitLinearInfo[] } | null = null;
const SIX_HOURS = 6 * 3600 * 1000;

/** Ҳамаи 300+ контрактҳои linear (кэш 6 соат) */
export async function listLinearInstruments(): Promise<BybitLinearInfo[]> {
  if (instrumentsCache && Date.now() - instrumentsCache.at < SIX_HOURS) return instrumentsCache.list;
  const out: BybitLinearInfo[] = [];
  let cursor = '';
  for (let page = 0; page < 5; page++) {
    const r = await bybit<{ list: BybitLinearInfo[]; nextPageCursor?: string }>(
      `/v5/market/instruments-info?category=linear&limit=1000${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`,
    );
    out.push(...r.list.filter((x) => (x.status ?? 'Trading') === 'Trading' && x.contractType === 'LinearPerpetual'));
    if (!r.nextPageCursor) break;
    cursor = r.nextPageCursor;
  }
  instrumentsCache = { at: Date.now(), list: out };
  return out;
}

/** Шамъҳо: [start, open, high, low, close, volume, turnover] (навтарин аввал) */
export async function bybitKline(symbol: string, interval: string, startSec: number, endSec: number): Promise<Candle[]> {
  const r = await bybit<{ list: string[][] }>(
    `/v5/market/kline?category=linear&symbol=${encodeURIComponent(symbol)}&interval=${interval}&start=${startSec * 1000}&end=${endSec * 1000}&limit=1000`,
  );
  return r.list
    .map((k) => ({ time: Math.floor(Number(k[0]) / 1000), open: Number(k[1]), high: Number(k[2]), low: Number(k[3]), close: Number(k[4]), volume: Number(k[5]) }))
    .filter((c) => isFinite(c.open) && isFinite(c.close))
    .sort((a, b) => a.time - b.time);
}

export async function bybitTicker(symbol: string) {
  const r = await bybit<{ list: Array<{ symbol: string; lastPrice: string; price24hPcnt: string; highPrice24h: string; lowPrice24h: string }> }>(
    `/v5/market/tickers?category=linear&symbol=${encodeURIComponent(symbol)}`,
  );
  const t = r.list[0];
  if (!t) throw new Error('Ticker not found');
  return { price: Number(t.lastPrice), changePct: Number(t.price24hPcnt) * 100, high: Number(t.highPrice24h), low: Number(t.lowPrice24h) };
}
