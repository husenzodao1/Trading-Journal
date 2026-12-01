/** Ҷустуҷӯи сетапҳои монанд: pgvector (топ 15) → DTW → топ 5 */
import 'server-only';
import type { SupabaseClient } from '@supabase/supabase-js';
import { candleFeatures, windowEndingAt, cosine, dtwSimilarity, combinedScore, isTimeframe, type Candle, type Timeframe } from '@tj/shared';
import { candlesAroundTrade } from './market/candles';
import { toPgVector } from './ai/embeddings';
import { HttpError } from './http';

export interface SimilarItem { id: string; pair: string; direction: 'BUY' | 'SELL'; score: number; pnl: number; rr: number; mood: string | null; tags: string[]; session: string; note: string; opened_at: string; sparkline: Candle[] }

async function windowFor(t: { pair: string; timeframe: string; opened_at: string; closed_at?: string | null }, userId: string, tfOverride?: Timeframe) {
  const tf: Timeframe = tfOverride ?? (isTimeframe(t.timeframe) ? t.timeframe : 'M15');
  const { candles } = await candlesAroundTrade(t, tf, userId, 40, 2);
  return windowEndingAt(candles, Math.floor(Date.parse(t.opened_at) / 1000));
}

export async function findSimilar(sb: SupabaseClient, userId: string, opts: { tradeId?: string; pair?: string; timeframe?: Timeframe }): Promise<{ base: string | null; items: SimilarItem[] }> {
  let baseWindow: Candle[] = [];
  let pair = opts.pair ?? null;
  let exclude: string | null = null;

  if (opts.tradeId) {
    const { data: t } = await sb.from('trades').select('id,pair,timeframe,opened_at,closed_at').eq('id', opts.tradeId).maybeSingle();
    if (!t) throw new HttpError(404, 'Савдо ёфт нашуд');
    baseWindow = await windowFor(t, userId, opts.timeframe);
    pair = pair ?? t.pair; exclude = t.id;
  } else if (pair) {
    // Ҳолати ҷории бозор: 16 шамъи охирин
    baseWindow = (await windowFor({ pair, timeframe: opts.timeframe ?? 'M15', opened_at: new Date().toISOString() }, userId, opts.timeframe)).slice(-16);
  } else throw new HttpError(422, 'trade_id ё pair лозим аст');

  const vec = candleFeatures(baseWindow);
  if (!vec) return { base: exclude, items: [] };

  const { data, error } = await sb.rpc('match_similar_trades', { p_vector: toPgVector(vec), p_pair: pair, p_exclude: exclude, p_limit: 15 });
  if (error) throw error;
  const rows = (data ?? []) as Array<{ id: string; pair: string; direction: 'BUY' | 'SELL'; timeframe: string; pnl: number; rr: number; opened_at: string; closed_at?: string; session: string; mood: string | null; tags: string[]; note: string; cosine: number }>;

  const refined = await Promise.all(rows.map(async (r) => {
    let w: Candle[] = [];
    try { w = await windowFor(r, userId, opts.timeframe); } catch { /* шамъ нест */ }
    const fv = candleFeatures(w);
    const cos = fv ? cosine(vec, fv) : Number(r.cosine);
    const dtw = w.length ? dtwSimilarity(baseWindow, w) : 0;
    return {
      id: r.id, pair: r.pair, direction: r.direction, score: combinedScore(cos, dtw), pnl: Number(r.pnl), rr: Number(r.rr),
      mood: r.mood, tags: r.tags ?? [], session: r.session, note: (r.note ?? '').slice(0, 140), opened_at: r.opened_at, sparkline: w,
    };
  }));
  refined.sort((a, b) => b.score - a.score);
  return { base: exclude, items: refined.slice(0, 5) };
}
