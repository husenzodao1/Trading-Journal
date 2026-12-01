/** POST /api/trades/:id/lock — қулф кардани савдои имрӯза (баъд тағйирнопазир) */
import { ok, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TRADE_COLUMNS, normalizeTrade } from '@/lib/trades';

export const preferredRegion = 'fra1';
type Ctx = { params: Promise<{ id: string }> };

export const POST = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  if (!/^[0-9a-f-]{36}$/i.test(id)) throw new HttpError(422, 'ID нодуруст');
  const { data, error } = await sb.from('trades').update({ is_locked: true, locked_at: new Date().toISOString() }).eq('id', id).select(TRADE_COLUMNS).single();
  if (error) throw error;
  return ok({ trade: normalizeTrade(data) });
});
