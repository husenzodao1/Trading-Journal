/** Хизматрасонии савдоҳо: ҳисоби автоматии маржа/PnL/R:R/сессия ва векторҳои фонӣ */
import 'server-only';
import {
  computeMargin, computeNetPnl, computeRR, classifySession, disciplineScore, candleFeatures, windowEndingAt,
  isTimeframe, type TradeCreate, type Instrument, type Timeframe,
} from '@tj/shared';
import { getInstrument } from './market/catalog';
import { yahooQuote } from './market/yahoo';
import { cryptoTicker } from './market/crypto';
import { candlesAroundTrade } from './market/candles';
import { srv } from './supabase/server';
import { embed, toPgVector } from './ai/embeddings';
import { HttpError } from './http';

const rateMemo = new Map<string, { at: number; v: number }>();
/** Қурби асъори квота → USD барои ҷуфтҳои кросс */
export async function quoteUsdRate(inst: Instrument): Promise<number | undefined> {
  if (inst.asset_class !== 'forex') return undefined;
  const quote = inst.symbol.slice(3, 6);
  if (quote === 'USD' || inst.symbol.startsWith('USD')) return undefined;
  const m = rateMemo.get(quote);
  if (m && Date.now() - m.at < 3600_000) return m.v;
  try {
    const { price } = await yahooQuote(`${quote}USD=X`);
    rateMemo.set(quote, { at: Date.now(), v: price });
    return price;
  } catch { return undefined; }
}

/** Нархи ҷории бозор (OKX/Gate.io барои крипто, Yahoo барои дигарон) */
export async function livePrice(inst: Instrument): Promise<number> {
  try {
    const q = inst.provider === 'okx_swap' || inst.provider === 'okx_spot' ? await cryptoTicker(inst.upstream_symbol) : await yahooQuote(inst.upstream_symbol);
    if (q.price > 0) return q.price;
  } catch { /* поён */ }
  throw new HttpError(502, 'Нархи ҷорӣ дастнорас аст — нархи даромадро дастӣ ворид кунед');
}

export async function buildTradeRow(userId: string, rawInput: TradeCreate, extra: Record<string, unknown> = {}) {
  const inst = await getInstrument(rawInput.pair);
  if (!inst) throw new HttpError(404, 'Асбоб ёфт нашуд. Аввал онро аз ҷустуҷӯ интихоб кунед');
  // Нархи даромад гузошта нашуда бошад → нархи ҳозираи бозор
  if (rawInput.order_type === 'limit' && rawInput.entry_price == null) throw new HttpError(422, 'Для лимитного ордера укажите цену');
  const input = { ...rawInput, entry_price: rawInput.entry_price ?? (await livePrice(inst)) };
  const rate = await quoteUsdRate(inst);
  const m = {
    symbol: inst.symbol, asset_class: inst.asset_class, contract_size: Number(inst.contract_size),
    direction: input.direction, entry: input.entry_price, exit: input.exit_price ?? null, sl: input.sl ?? null,
    lot: input.lot, leverage: input.leverage, commission: input.commission, swap: input.swap, quoteUsdRate: rate,
  };
  const checked = input.discipline_rules.filter((r) => r.checked).map((r) => r.label);
  const closed = input.status === 'CLOSED' && input.exit_price != null;
  const pending = input.order_type === 'limit' && input.status === 'PENDING';
  return {
    user_id: userId,
    pair: inst.symbol,
    direction: input.direction,
    timeframe: input.timeframe,
    entry_price: input.entry_price,
    exit_price: input.exit_price ?? null,
    sl: input.sl ?? null,
    tp: input.tp ?? null,
    lot: input.lot,
    leverage: input.leverage,
    margin: computeMargin(m),
    commission: input.commission,
    swap: input.swap,
    pnl: closed ? computeNetPnl(m) : 0,
    rr: closed ? computeRR(m) : 0,
    status: closed ? 'CLOSED' : pending ? 'PENDING' : 'OPEN',
    order_type: input.order_type,
    opened_at: input.opened_at,
    closed_at: closed ? input.closed_at ?? input.opened_at : null,
    session: classifySession(input.opened_at),
    note: input.note,
    mood: input.mood ?? null,
    tags: input.tags,
    discipline_rules: input.discipline_rules,
    discipline_score: disciplineScore(checked, input.discipline_rules.map((r) => r.label)),
    screenshot_paths: input.screenshot_paths,
    ...extra,
  };
}

/** Пуркунии фонии candle_vector ва note_embedding (триггер инро иҷозат медиҳад) */
export async function backfillVectors(trade: { id: string; user_id: string; pair: string; timeframe: string; opened_at: string; closed_at?: string | null; note?: string }) {
  const patch: Record<string, string> = {};
  try {
    const tf: Timeframe = isTimeframe(trade.timeframe) ? trade.timeframe : 'M15';
    const { candles } = await candlesAroundTrade(trade, tf, trade.user_id, 40, 2);
    const w = windowEndingAt(candles, Math.floor(Date.parse(trade.opened_at) / 1000));
    const f = candleFeatures(w);
    if (f) patch.candle_vector = toPgVector(f);
  } catch (e) { console.warn('[vector] candles', (e as Error).message); }
  if (trade.note?.trim()) {
    const v = await embed(trade.note);
    if (v) patch.note_embedding = toPgVector(v);
  }
  if (Object.keys(patch).length) {
    try { await srv('srv_set_trade_vectors', { p_id: trade.id, p_candle: patch.candle_vector ?? null, p_note: patch.note_embedding ?? null }); }
    catch (e) { console.warn('[vector] update', (e as Error).message); }
  }
}

export const TRADE_COLUMNS = 'id,user_id,broker_ticket,source,pair,direction,timeframe,entry_price,exit_price,sl,tp,lot,leverage,margin,commission,swap,pnl,rr,status,opened_at,closed_at,session,note,mood,tags,discipline_rules,discipline_score,screenshot_paths,is_locked,locked_at,created_at,updated_at,order_type,close_reason';

export function normalizeTrade<T extends Record<string, unknown>>(t: T) {
  const n = (k: string) => (t[k] == null ? null : Number(t[k]));
  return { ...t, entry_price: n('entry_price'), exit_price: n('exit_price'), sl: n('sl'), tp: n('tp'), lot: n('lot'), margin: n('margin'), commission: n('commission'), swap: n('swap'), pnl: n('pnl'), rr: n('rr') };
}
