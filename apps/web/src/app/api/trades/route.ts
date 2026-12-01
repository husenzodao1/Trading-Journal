/** GET /api/trades — рӯйхат; POST /api/trades — савдои нав (ҳисоби худкор) */
import { after } from 'next/server';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { buildTradeRow, backfillVectors, TRADE_COLUMNS, normalizeTrade } from '@/lib/trades';
import { TradeCreateSchema } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 30;

export const GET = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const u = new URL(req.url);
  let q = sb.from('trades').select(TRADE_COLUMNS).order('opened_at', { ascending: false }).limit(Math.min(Number(u.searchParams.get('limit') ?? 1000), 5000));
  const pair = u.searchParams.get('pair');
  if (pair) q = q.eq('pair', pair.toUpperCase());
  const since = u.searchParams.get('since');
  if (since) q = q.gte('updated_at', since);
  const { data, error } = await q;
  if (error) throw error;
  return ok({ trades: (data ?? []).map(normalizeTrade) });
});

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const input = await parseBody(req, TradeCreateSchema);
  const row = await buildTradeRow(user.id, input, { source: 'manual' });
  const { data, error } = await sb.from('trades').insert(row).select(TRADE_COLUMNS).single();
  if (error) throw error;

  after(async () => {
    await backfillVectors({ ...data, user_id: user.id });
    // Телеметрия: даромади зуд пас аз зарар (нишонаи revenge trading)
    const { data: prev } = await sb.from('trades').select('pnl,closed_at,opened_at,lot').neq('id', data.id).lte('opened_at', data.opened_at).order('opened_at', { ascending: false }).limit(1);
    const p = prev?.[0];
    const gap = p ? (Date.parse(data.opened_at) - Date.parse(p.closed_at ?? p.opened_at)) / 60000 : Infinity;
    await sb.from('user_activity_logs').insert([
      { user_id: user.id, event_type: 'trade_create', pair: data.pair, trade_id: data.id, metadata: { direction: data.direction, lot: data.lot } },
      ...(p && Number(p.pnl) < 0 && gap >= 0 && gap <= 30 ? [{ user_id: user.id, event_type: 'rapid_reentry_after_loss', pair: data.pair, trade_id: data.id, metadata: { gap_min: Math.round(gap), prev_pnl: Number(p.pnl) } }] : []),
    ]);
  });
  return ok({ trade: normalizeTrade(data) }, { status: 201 });
});
