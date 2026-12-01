/** POST /api/market/instruments/ensure — сабти рамзи навёфта дар каталог */
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { ensureInstrument } from '@/lib/market/catalog';
import { EnsureInstrumentSchema, FEATURED_BY_SYMBOL } from '@tj/shared';

export const preferredRegion = 'fra1';

export const POST = route(async (req: Request) => {
  await requireUser(req);
  const body = await parseBody(req, EnsureInstrumentSchema);
  const featured = FEATURED_BY_SYMBOL.get(body.symbol.toUpperCase());
  const inst = featured ?? { ...body, symbol: body.symbol.toUpperCase(), is_featured: false, sort_order: 1000 };
  await ensureInstrument(inst);
  return ok({ instrument: inst });
});
