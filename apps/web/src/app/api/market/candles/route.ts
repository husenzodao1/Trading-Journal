/** GET /api/market/candles?symbol=&tf=&from=&to=&limit= */
import { ok, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { getCandles } from '@/lib/market/candles';
import { isTimeframe } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';

const int = (v: string | null) => (v && /^\d+$/.test(v) ? Number(v) : undefined);

export const GET = route(async (req: Request) => {
  const { user } = await requireUser(req);
  const u = new URL(req.url);
  const symbol = u.searchParams.get('symbol')?.toUpperCase();
  const tf = u.searchParams.get('tf') ?? 'M15';
  if (!symbol || !isTimeframe(tf)) throw new HttpError(422, 'symbol ё tf нодуруст');
  const r = await getCandles({ symbol, tf, from: int(u.searchParams.get('from')), to: int(u.searchParams.get('to')), limit: int(u.searchParams.get('limit')), userId: user.id });
  return ok(r);
});
