/**
 * Фючерсҳои perpetual-и крипто (USDT-margined) — манбаъҳои КУШОД ва БЕ КАЛИД:
 *   1) OKX v5 (асосӣ): рӯйхати 500+ USDT-SWAP, шамъҳо, нархи охирин;
 *   2) Gate.io v4 Futures (захиравӣ): шамъҳо ва нарх, агар OKX дастнорас бошад.
 * Ҳеҷ гуна ҳисоб, баланс ё савдо аз биржа хонда намешавад.
 */
import { fetchJson } from './fetch';
import { OKX_BAR, GATE_INTERVAL, isOkxLinearUsdt, isOkxSpotUsdt, type OkxSpotInfo, type OkxSwapInfo, type Candle, type Timeframe } from '@tj/shared';

const OKX = ['https://www.okx.com', 'https://aws.okx.com'];
const GATE = 'https://api.gateio.ws/api/v4';

interface OkxResp<T> { code: string; msg: string; data: T }
async function okx<T>(path: string): Promise<T> {
  let last: unknown;
  for (const h of OKX) {
    try {
      const r = await fetchJson<OkxResp<T>>(`${h}${path}`, { timeoutMs: 7000 });
      if (r.code !== '0') throw new Error(`OKX ${r.code}: ${r.msg}`);
      return r.data;
    } catch (e) { last = e; }
  }
  throw last instanceof Error ? last : new Error('OKX unreachable');
}

/** BTC-USDT-SWAP → BTC_USDT (Gate.io) */
const gateContract = (instId: string) => instId.replace(/-SWAP$/, '').replace('-', '_');

let cache: { at: number; list: OkxSwapInfo[] } | null = null;
/** Ҳамаи фючерсҳои фаъоли USDT (кэш 6 соат) */
export async function listCryptoPerps(): Promise<OkxSwapInfo[]> {
  if (cache && Date.now() - cache.at < 6 * 3600_000) return cache.list;
  const all = await okx<OkxSwapInfo[]>('/api/v5/public/instruments?instType=SWAP');
  const list = all.filter(isOkxLinearUsdt);
  cache = { at: Date.now(), list };
  return list;
}

let spotCache: { at: number; list: OkxSpotInfo[] } | null = null;
/** All live OKX USDT spot pairs (cached 6 h) */
export async function listCryptoSpots(): Promise<OkxSpotInfo[]> {
  if (spotCache && Date.now() - spotCache.at < 6 * 3600_000) return spotCache.list;
  const all = await okx<OkxSpotInfo[]>('/api/v5/public/instruments?instType=SPOT');
  const list = all.filter(isOkxSpotUsdt);
  spotCache = { at: Date.now(), list };
  return list;
}
const isSpotId = (instId: string) => !instId.endsWith('-SWAP');

/** Шамъҳо дар фосилаи [start, end] (сония), аз кӯҳна ба нав */
export async function cryptoKlines(instId: string, tf: Timeframe, startSec: number, endSec: number): Promise<Candle[]> {
  try {
    const out = new Map<number, Candle>();
    let after = endSec * 1000 + 1;
    for (let page = 0; page < 15; page++) {
      const rows = await okx<string[][]>(`/api/v5/market/history-candles?instId=${encodeURIComponent(instId)}&bar=${OKX_BAR[tf]}&after=${after}&limit=100`);
      if (!rows.length) break;
      for (const k of rows) {
        const t = Math.floor(Number(k[0]) / 1000);
        if (t >= startSec && t <= endSec) out.set(t, { time: t, open: Number(k[1]), high: Number(k[2]), low: Number(k[3]), close: Number(k[4]), volume: Number(k[6] ?? k[5]) });
      }
      const oldest = Number(rows[rows.length - 1]![0]);
      if (oldest <= startSec * 1000 || rows.length < 100) break;
      after = oldest;
    }
    if (out.size) return [...out.values()].filter((c) => isFinite(c.open) && isFinite(c.close)).sort((a, b) => a.time - b.time);
  } catch { /* → Gate.io */ }
  if (isSpotId(instId)) {
    // Gate spot: [t, quoteVol, close, high, low, open, baseVol, closed]
    const sr = await fetchJson<string[][]>(`${GATE}/spot/candlesticks?currency_pair=${instId.replace('-', '_')}&interval=${GATE_INTERVAL[tf]}&from=${startSec}&to=${endSec}`, { timeoutMs: 8000 });
    return sr.map((k) => ({ time: Number(k[0]), open: Number(k[5]), high: Number(k[3]), low: Number(k[4]), close: Number(k[2]), volume: Number(k[6] ?? k[1]) })).sort((a, b) => a.time - b.time);
  }
  const rows = await fetchJson<Array<{ t: number; o: string; h: string; l: string; c: string; v: number | string }>>(
    `${GATE}/futures/usdt/candlesticks?contract=${gateContract(instId)}&interval=${GATE_INTERVAL[tf]}&from=${startSec}&to=${endSec}`, { timeoutMs: 8000 });
  return rows.map((k) => ({ time: k.t, open: Number(k.o), high: Number(k.h), low: Number(k.l), close: Number(k.c), volume: Number(k.v) })).sort((a, b) => a.time - b.time);
}

export async function cryptoTicker(instId: string) {
  try {
    const [t] = await okx<Array<{ last: string; open24h: string; high24h: string; low24h: string }>>(`/api/v5/market/ticker?instId=${encodeURIComponent(instId)}`);
    if (!t) throw new Error('no ticker');
    const price = Number(t.last), open = Number(t.open24h);
    return { price, changePct: open ? ((price - open) / open) * 100 : 0, high: Number(t.high24h), low: Number(t.low24h) };
  } catch {
    const url = isSpotId(instId) ? `${GATE}/spot/tickers?currency_pair=${instId.replace('-', '_')}` : `${GATE}/futures/usdt/tickers?contract=${gateContract(instId)}`;
    const [g] = await fetchJson<Array<{ last: string; change_percentage: string; high_24h: string; low_24h: string }>>(url, { timeoutMs: 7000 });
    if (!g) throw new Error('Ticker not found');
    return { price: Number(g.last), changePct: Number(g.change_percentage), high: Number(g.high_24h), low: Number(g.low_24h) };
  }
}
