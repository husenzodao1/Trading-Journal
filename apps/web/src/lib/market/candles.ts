/**
 * Муҳаррики шамъҳо бо 3 сатҳ:
 *   1) шамъҳои брокери MT5-и худи корбар (source = 'mt5:<userId>');
 *   2) кэши доимии Supabase `candle_blocks` — блокҳои фишурдаи 512 шамъӣ (lz4), таърих ҳеҷ гоҳ нест намешавад;
 *   3) манбаи бе калид: OKX / Gate.io (крипто) ё Yahoo Chart (H4 аз H1 ҷамъ мешавад).
 */
import 'server-only';
import {
  TF_SECONDS, bestAvailableTf, YAHOO_INTERVAL, YAHOO_MAX_DAYS, TIP_REFRESH_SEC, aggregateCandles,
  type Candle, type Timeframe, type Instrument,
} from '@tj/shared';
import { serverClient, srv } from '../supabase/server';
import { cryptoKlines } from './crypto';
import { yahooChart } from './yahoo';
import { getInstrument } from './catalog';
import { HttpError } from '../http';

export interface CandleResult { symbol: string; timeframe: Timeframe; decimals: number; source: string; candles: Candle[] }

const isCrypto = (inst: Instrument) => inst.provider === 'okx_swap' || inst.provider === 'okx_spot' || inst.asset_class === 'crypto_perp' && inst.provider !== 'mt5';
const sourceOf = (inst: Instrument) => (isCrypto(inst) ? 'okx' : 'yahoo');

async function fetchUpstream(inst: Instrument, tf: Timeframe, start: number, end: number): Promise<Candle[]> {
  if (isCrypto(inst)) {
    const instId = inst.provider === 'okx_spot' || inst.upstream_symbol.endsWith('-SWAP') ? inst.upstream_symbol : `${inst.symbol.replace(/USDT$/, '')}-USDT-SWAP`;
    return cryptoKlines(instId, tf, start, end);
  }
  if (inst.provider === 'mt5') return [];
  const maxAge = YAHOO_MAX_DAYS[tf] * 86400;
  const now = Math.floor(Date.now() / 1000);
  const s = Math.max(start, now - maxAge);
  if (s >= end) return [];
  const { candles } = await yahooChart(inst.upstream_symbol, YAHOO_INTERVAL[tf], s, end);
  return tf === 'H4' ? aggregateCandles(candles, TF_SECONDS.H4) : candles;
}

async function readCache(symbol: string, tf: Timeframe, source: string, start: number, end: number) {
  // Candles live in compressed blocks of 512 (candle_blocks, lz4); the RPC unpacks only the blocks in range
  const { data, error } = await serverClient().rpc('candles_range', { p_symbol: symbol, p_tf: tf, p_source: source, p_start: start, p_end: end, p_limit: 3000 });
  if (error) throw error;
  const rows = (data ?? []) as Array<{ ts: number | string; open: number; high: number; low: number; close: number; volume: number; fetched_at: string }>;
  return rows.map((r) => ({ time: Number(r.ts), open: r.open, high: r.high, low: r.low, close: r.close, volume: r.volume, fetched_at: r.fetched_at }));
}

export async function writeCache(symbol: string, tf: Timeframe, source: string, candles: Candle[]) {
  if (!candles.length) return;
  const nowIso = new Date().toISOString();
  const rows = candles.map((c) => ({ symbol, timeframe: tf, source, ts: c.time, open: c.open, high: c.high, low: c.low, close: c.close, volume: c.volume ?? 0, fetched_at: nowIso }));
  for (let i = 0; i < rows.length; i += 500) {
    try { await srv('srv_upsert_candles', { p_rows: rows.slice(i, i + 500) }); }
    catch (e) { console.error('[candles] cache write', (e as Error).message); }
  }
}

export async function getCandles(opts: { symbol: string; tf: Timeframe; from?: number; to?: number; limit?: number; userId?: string }): Promise<CandleResult> {
  const inst = await getInstrument(opts.symbol);
  if (!inst) throw new HttpError(404, 'Асбоб ёфт нашуд');
  const tfSec = TF_SECONDS[opts.tf];
  const now = Math.floor(Date.now() / 1000);
  const limit = Math.min(Math.max(opts.limit ?? 300, 10), 1500);
  const end = Math.min(opts.to ?? now, now);
  const weekendFactor = inst.asset_class.startsWith('crypto') ? 1 : inst.asset_class === 'stock' ? 4 : 1.6;
  const start = opts.from ?? end - Math.ceil(limit * tfSec * weekendFactor);
  const base = { symbol: inst.symbol, timeframe: opts.tf, decimals: inst.decimals };

  // Сатҳи 1: MT5-и корбар
  if (opts.userId) {
    const mt5 = await readCache(inst.symbol, opts.tf, `mt5:${opts.userId}`, start, end);
    if (mt5.length >= 20) return { ...base, source: 'mt5', candles: strip(mt5).slice(-limit) };
  }

  // Сатҳи 2: кэш
  const source = sourceOf(inst);
  const cached = await readCache(inst.symbol, opts.tf, source, start, end);
  const isLive = now - end < tfSec * 2;
  const latest = cached[cached.length - 1];
  const expected = Math.floor((end - start) / tfSec / weekendFactor);
  const needHist = isLive ? cached.length < Math.min(expected, limit) * 0.6 : cached.length < Math.min(20, expected * 0.3);
  const tipStale = isLive && (!latest || Date.now() - Date.parse(latest.fetched_at) > TIP_REFRESH_SEC[opts.tf] * 1000 || latest.time < end - 2 * tfSec);

  if (!needHist && !tipStale) return { ...base, source: 'cache', candles: strip(cached).slice(-limit) };

  // Сатҳи 3: манбаи бе калид
  try {
    const fetchStart = needHist ? start : Math.max(start, (latest?.time ?? start) - tfSec * 3);
    const fresh = await fetchUpstream(inst, opts.tf, fetchStart, end);
    const merged = new Map<number, Candle>();
    for (const c of strip(cached)) merged.set(c.time, c);
    for (const c of fresh) merged.set(c.time, c);
    const all = [...merged.values()].filter((c) => c.time >= start && c.time <= end).sort((a, b) => a.time - b.time);
    // Шамъи охирини кушода ҳам сабт мешавад — дар даъвати навбатӣ нав мешавад
    void writeCache(inst.symbol, opts.tf, source, fresh);
    return { ...base, source, candles: all.slice(-limit) };
  } catch (e) {
    if (cached.length) return { ...base, source: 'cache-stale', candles: strip(cached).slice(-limit) };
    throw new HttpError(502, 'Манбаи нархҳо ҳоло дастнорас аст', String((e as Error).message));
  }
}

function strip(rows: Array<Candle & { fetched_at?: string }>): Candle[] {
  return rows.map(({ time, open, high, low, close, volume }) => ({ time, open, high, low, close, volume }));
}

/** Шамъҳо дар атрофи як савдо (барои чарт, AI, монандӣ) */
export async function candlesAroundTrade(t: { pair: string; timeframe?: string | null; opened_at: string; closed_at?: string | null }, requestedTf: Timeframe, userId?: string, before = 48, after = 24) {
  const open = Math.floor(Date.parse(t.opened_at) / 1000);
  const close = t.closed_at ? Math.floor(Date.parse(t.closed_at) / 1000) : open;
  const inst = await getInstrument(t.pair);
  // Yahoo маълумоти дақиқаинаи кӯҳнаро нигоҳ намедорад → таймфрейми дастрас
  const ageDays = (Date.now() / 1000 - open) / 86400;
  const tf = inst?.provider === 'yahoo' ? bestAvailableTf(requestedTf, ageDays + 1) : requestedTf;
  const tfSec = TF_SECONDS[tf];
  const wf = inst?.asset_class?.startsWith('crypto') ? 1 : inst?.asset_class === 'stock' ? 4 : 1.6;
  const from = open - Math.ceil(before * tfSec * wf);
  const to = close + Math.ceil(after * tfSec * wf);
  return getCandles({ symbol: t.pair, tf, from, to, limit: 1500, userId });
}
