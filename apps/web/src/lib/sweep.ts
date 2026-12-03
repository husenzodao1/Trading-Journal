/**
 * Sweeper — automatic order execution:
 *  • PENDING (limit) → OPEN when a candle touches the limit price;
 *  • OPEN → CLOSED when a candle touches SL or TP (SL wins if both are inside one candle — conservative);
 * walking real candles since the last check, so hits that happened while the app was closed are caught
 * at the exact price and candle time. Runs every 2 minutes from pg_cron, and on app requests.
 */
import 'server-only';
import { TF_SECONDS, YAHOO_MAX_DAYS, classifySession, computeMargin, computeNetPnl, computeRR, type Candle, type Timeframe } from '@tj/shared';
import { getCandles } from './market/candles';
import { getInstrument } from './market/catalog';
import { quoteUsdRate } from './trades';
import { srv } from './supabase/server';

interface LiveTrade {
  id: string; user_id: string; pair: string; direction: 'BUY' | 'SELL'; status: 'OPEN' | 'PENDING';
  entry_price: number | string; sl: number | string | null; tp: number | string | null; lot: number | string; leverage: number;
  commission: number | string; swap: number | string; opened_at: string; created_at: string; last_checked_at: string | null;
}
export interface SweepEvent { id: string; user_id: string; pair: string; kind: 'filled' | 'sl' | 'tp'; price: number; at: string }

const num = (v: unknown) => (v == null ? null : Number(v));
const ORDER: Timeframe[] = ['M1', 'M5', 'M15', 'H1', 'H4'];

/** Smallest timeframe that covers the range in ≤ 1400 candles (and that the source still serves) */
function pickTf(fromSec: number, nowSec: number): Timeframe {
  const span = nowSec - fromSec;
  for (const tf of ORDER) if (span / TF_SECONDS[tf] <= 1400 && span / 86400 <= YAHOO_MAX_DAYS[tf] - 1) return tf;
  return 'D1';
}

/** Pure: walk candles and decide what happens (exported for tests) */
export function evaluate(t: { direction: 'BUY' | 'SELL'; status: 'OPEN' | 'PENDING'; entry: number; sl: number | null; tp: number | null }, candles: Candle[]) {
  let status = t.status;
  let filledAt: number | null = null;
  for (let i = 0; i < candles.length; i++) {
    const c = candles[i]!;
    if (status === 'PENDING') {
      if (c.low <= t.entry && c.high >= t.entry) { status = 'OPEN'; filledAt = c.time; }
      continue; // SL/TP checked from the next candle after the fill
    }
    const buy = t.direction === 'BUY';
    const hitSl = t.sl != null && (buy ? c.low <= t.sl : c.high >= t.sl);
    const hitTp = t.tp != null && (buy ? c.high >= t.tp : c.low <= t.tp);
    if (hitSl) return { status: 'CLOSED' as const, filledAt, reason: 'sl' as const, exit: t.sl!, closedAt: c.time };
    if (hitTp) return { status: 'CLOSED' as const, filledAt, reason: 'tp' as const, exit: t.tp!, closedAt: c.time };
  }
  return { status, filledAt, reason: null, exit: null, closedAt: null };
}

async function processTrade(t: LiveTrade, events: SweepEvent[]) {
  const entry = Number(t.entry_price);
  const sl = num(t.sl) && num(t.sl)! > 0 ? num(t.sl) : null; const tp = num(t.tp) && num(t.tp)! > 0 ? num(t.tp) : null;
  if (t.status === 'OPEN' && sl == null && tp == null) return;
  const inst = await getInstrument(t.pair);
  if (!inst) return;
  const nowSec = Math.floor(Date.now() / 1000);
  const base = t.status === 'PENDING' ? t.created_at : t.opened_at;
  const fromSec = Math.floor(Date.parse(t.last_checked_at && Date.parse(t.last_checked_at) > Date.parse(base) ? t.last_checked_at : base) / 1000);
  const tf = pickTf(fromSec, nowSec);
  const tfSec = TF_SECONDS[tf];
  const { candles } = await getCandles({ symbol: t.pair, tf, from: fromSec - tfSec, to: nowSec, limit: 1500 });
  // Only candles that start at/after the reference time (no pre-entry prices)
  const resumed = !!t.last_checked_at && Date.parse(t.last_checked_at) > Date.parse(base);
  const list = candles.filter((c) => c.time >= (resumed ? fromSec : Math.ceil(fromSec / tfSec) * tfSec));
  const r = evaluate({ direction: t.direction, status: t.status, entry, sl, tp }, list);
  const last = list[list.length - 1];
  // Re-check the still-forming last candle next time
  const checked = new Date(((last?.time ?? fromSec)) * 1000).toISOString();
  const patch: Record<string, unknown> = { last_checked_at: checked };
  const openedAt = r.filledAt != null ? new Date(r.filledAt * 1000).toISOString() : t.opened_at;
  if (r.filledAt != null) {
    patch.status = 'OPEN'; patch.opened_at = openedAt; patch.session = classifySession(openedAt);
    events.push({ id: t.id, user_id: t.user_id, pair: t.pair, kind: 'filled', price: entry, at: openedAt });
  }
  if (r.status === 'CLOSED' && r.exit != null && r.closedAt != null) {
    const rate = await quoteUsdRate(inst);
    const m = {
      symbol: inst.symbol, asset_class: inst.asset_class, contract_size: Number(inst.contract_size), direction: t.direction,
      entry, exit: r.exit, sl, lot: Number(t.lot), leverage: t.leverage, commission: Number(t.commission), swap: Number(t.swap), quoteUsdRate: rate,
    };
    Object.assign(patch, {
      status: 'CLOSED', exit_price: r.exit, closed_at: new Date(r.closedAt * 1000).toISOString(), close_reason: r.reason,
      pnl: computeNetPnl(m), rr: computeRR(m), margin: computeMargin(m),
    });
    events.push({ id: t.id, user_id: t.user_id, pair: t.pair, kind: r.reason!, price: r.exit, at: patch.closed_at as string });
  }
  await srv('srv_trade_transition', { p_id: t.id, p_patch: patch });
}

/** Sweep all live trades (or only one user's). Never throws; returns what happened. */
export async function sweep(onlyUser?: string, budgetMs = 25_000): Promise<{ checked: number; events: SweepEvent[]; errors: number }> {
  const started = Date.now();
  const events: SweepEvent[] = [];
  let errors = 0; let checked = 0;
  let list: LiveTrade[] = [];
  try { list = (await srv<LiveTrade[]>('srv_sweep_candidates')) ?? []; } catch (e) { console.error('[sweep] candidates', (e as Error).message); return { checked, events, errors: 1 }; }
  if (onlyUser) list = list.filter((t) => t.user_id === onlyUser);
  for (const t of list) {
    if (Date.now() - started > budgetMs) break;
    try { await processTrade(t, events); checked++; } catch (e) { errors++; console.error('[sweep]', t.id, (e as Error).message); }
  }
  return { checked, events, errors };
}
