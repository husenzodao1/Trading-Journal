/** GET /api/similarity?trade_id=&pair=&tf= — топ-5 сетапи монанд */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { findSimilar } from '@/lib/similarity';
import { isTimeframe } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 30;

export const GET = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const u = new URL(req.url);
  const tf = u.searchParams.get('tf');
  const r = await findSimilar(sb, user.id, {
    tradeId: u.searchParams.get('trade_id') ?? undefined,
    pair: u.searchParams.get('pair')?.toUpperCase() ?? undefined,
    timeframe: isTimeframe(tf) ? tf : undefined,
  });
  void sb.from('user_activity_logs').insert({ user_id: user.id, event_type: 'similarity_open', trade_id: r.base, metadata: { results: r.items.length } });
  return ok(r);
});
