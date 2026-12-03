/** GET /api/market/quote?symbol= — нархи охирин */
import { ok, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { getInstrument } from '@/lib/market/catalog';
import { cryptoTicker } from '@/lib/market/crypto';
import { yahooQuote } from '@/lib/market/yahoo';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';

export const GET = route(async (req: Request) => {
  await requireUser(req);
  const symbol = new URL(req.url).searchParams.get('symbol')?.toUpperCase();
  if (!symbol) throw new HttpError(422, 'symbol лозим аст');
  const inst = await getInstrument(symbol);
  if (!inst) throw new HttpError(404, 'Асбоб ёфт нашуд');
  try {
    const q = inst.provider === 'okx_swap' || inst.provider === 'okx_spot' ? await cryptoTicker(inst.upstream_symbol) : await yahooQuote(inst.upstream_symbol);
    return ok({ symbol, decimals: inst.decimals, ...q, at: Date.now() });
  } catch {
    throw new HttpError(502, 'Нарх ҳоло дастнорас аст');
  }
});
