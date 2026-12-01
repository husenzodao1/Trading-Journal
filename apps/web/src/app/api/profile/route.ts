/** GET / PATCH /api/profile — баланси дастӣ, лимити рӯзона, плечо, рамзҳои пинкардашуда */
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { ProfileUpdateSchema } from '@tj/shared';

const COLS = 'id,manual_balance,daily_loss_limit_pct,default_leverage,default_pair,pinned_symbols,timezone,created_at,updated_at';

export const GET = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const { data, error } = await sb.from('profiles').select(COLS).eq('id', user.id).single();
  if (error) throw error;
  return ok({ profile: data });
});

export const PATCH = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const body = await parseBody(req, ProfileUpdateSchema);
  if (body.timezone) { try { new Intl.DateTimeFormat('en', { timeZone: body.timezone }); } catch { delete body.timezone; } }
  const { data, error } = await sb.from('profiles').update(body).eq('id', user.id).select(COLS).single();
  if (error) throw error;
  return ok({ profile: data });
});
