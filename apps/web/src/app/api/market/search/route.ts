/** GET /api/market/search?q=&category= — ҷустуҷӯи универсалии бе калид */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { searchInstruments } from '@/lib/market/search';
import type { InstrumentCategory } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
const CATS = new Set(['featured', 'crypto', 'forex', 'index_metal', 'stock']);

export const GET = route(async (req: Request) => {
  await requireUser(req);
  const u = new URL(req.url);
  const q = (u.searchParams.get('q') ?? '').slice(0, 40);
  const c = u.searchParams.get('category');
  const items = await searchInstruments(q, c && CATS.has(c) ? (c as InstrumentCategory) : null);
  return ok({ items }, { headers: { 'Cache-Control': 'private, max-age=20' } });
});
