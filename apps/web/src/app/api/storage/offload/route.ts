/**
 * POST /api/storage/offload — бастаҳои пурра барои нигоҳдорӣ дар телефон
 * (савдо + шамъҳо + скриншотҳо бо URL-и имзошуда + checksum).
 * Танҳо вақте ки база дар ҳолати «сахт» (≥ 85%) аст.
 */
import { z } from 'zod';
import { ok, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TRADE_COLUMNS, normalizeTrade } from '@/lib/trades';
import { candlesAroundTrade } from '@/lib/market/candles';
import { tradeChecksum } from '@/lib/offload';
import { isTimeframe } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 60;

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const { limit } = z.object({ limit: z.number().int().min(1).max(100).default(40) }).parse(await req.json().catch(() => ({})));
  const { data: status } = await sb.rpc('storage_status');
  if (status?.level !== 'hard') return ok({ level: status?.level ?? 'ok', bundles: [] });
  const { data: ids, error } = await sb.rpc('offload_candidates', { p_limit: limit });
  if (error) throw error;
  const idList = ((ids ?? []) as unknown[]).map((x) => (typeof x === 'string' ? x : (x as { offload_candidates: string }).offload_candidates));
  if (!idList.length) return ok({ level: 'hard', bundles: [] });
  const { data: trades } = await sb.from('trades').select(TRADE_COLUMNS).in('id', idList).order('opened_at');
  if (!trades) throw new HttpError(500, 'Хато');

  const bundles = await Promise.all(trades.map(async (raw) => {
    const t = normalizeTrade(raw);
    let candles: unknown[] = [], tf = t.timeframe as string;
    try {
      const r = await candlesAroundTrade(t, isTimeframe(t.timeframe) ? t.timeframe : 'M15', user.id, 60, 30);
      candles = r.candles; tf = r.timeframe;
    } catch { /* бе шамъ */ }
    let screenshots: Array<{ path: string; url: string }> = [];
    if (t.screenshot_paths?.length) {
      const { data } = await sb.storage.from('trade-media').createSignedUrls(t.screenshot_paths, 1800);
      screenshots = (data ?? []).flatMap((d) => (d.signedUrl && d.path ? [{ path: d.path, url: d.signedUrl }] : []));
    }
    return { trade: t, candles_tf: tf, candles, screenshots, checksum: tradeChecksum(raw) };
  }));
  return ok({ level: 'hard', bundles });
});
