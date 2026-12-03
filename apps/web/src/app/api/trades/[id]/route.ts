/** GET / PATCH / DELETE /api/trades/:id — тағйирнопазирии таърих дар сатҳи база кафолат дода мешавад */
import { after } from 'next/server';
import { ok, parseBody, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { buildTradeRow, backfillVectors, livePrice, TRADE_COLUMNS, normalizeTrade } from '@/lib/trades';
import { getInstrument } from '@/lib/market/catalog';
import { TradeUpdateSchema, TradeCreateSchema } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
type Ctx = { params: Promise<{ id: string }> };

const uuid = (id: string) => { if (!/^[0-9a-f-]{36}$/i.test(id)) throw new HttpError(422, 'ID нодуруст'); return id; };

export const GET = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const { data, error } = await sb.from('trades').select(TRADE_COLUMNS).eq('id', uuid(id)).maybeSingle();
  if (error) throw error;
  if (!data) throw new HttpError(404, 'Савдо ёфт нашуд');
  return ok({ trade: normalizeTrade(data) });
});

export const PATCH = route(async (req: Request, { params }: Ctx) => {
  const { sb, user } = await requireUser(req);
  const { id } = await params;
  const patch = await parseBody(req, TradeUpdateSchema);
  const { data: cur } = await sb.from('trades').select(TRADE_COLUMNS).eq('id', uuid(id)).maybeSingle();
  if (!cur) throw new HttpError(404, 'Савдо ёфт нашуд');

  // Бастани савдои кушода: агар нархи баромад набошад — нархи ҷорӣ
  if (patch.status === 'CLOSED' && cur.status === 'OPEN') {
    if (patch.exit_price == null) { const inst = await getInstrument(cur.pair); if (inst) patch.exit_price = await livePrice(inst); }
    patch.closed_at = patch.closed_at ?? new Date().toISOString();
  }
  const closingNow = patch.status === 'CLOSED' && cur.status !== 'CLOSED';
  const merged = TradeCreateSchema.parse({
    pair: cur.pair, direction: cur.direction, timeframe: cur.timeframe, entry_price: cur.entry_price, exit_price: cur.exit_price,
    sl: cur.sl, tp: cur.tp, lot: cur.lot, leverage: cur.leverage, commission: cur.commission, swap: cur.swap, status: cur.status, order_type: cur.order_type,
    opened_at: new Date(cur.opened_at).toISOString(), closed_at: cur.closed_at ? new Date(cur.closed_at).toISOString() : null,
    note: cur.note, mood: cur.mood, tags: cur.tags, discipline_rules: cur.discipline_rules, screenshot_paths: cur.screenshot_paths,
    ...Object.fromEntries(Object.entries(patch).filter(([k, v]) => v !== undefined && k !== 'is_locked')),
  });
  const row = await buildTradeRow(user.id, merged);
  let upd: Record<string, unknown> = { ...row };
  delete upd.user_id;
  // Annotation-only edits (note, emotion, tags, discipline, screenshots) never touch prices/PnL —
  // so they are allowed on past and locked trades too
  const ANN = ['note', 'mood', 'tags', 'discipline_rules', 'screenshot_paths'];
  const keys = Object.entries(patch).filter(([, v]) => v !== undefined).map(([k]) => k);
  if (keys.length && keys.every((k) => ANN.includes(k))) {
    upd = Object.fromEntries(keys.map((k) => [k, (row as Record<string, unknown>)[k]]));
    if (keys.includes('discipline_rules')) upd.discipline_score = row.discipline_score;
  }
  if (patch.is_locked) { upd.is_locked = true; upd.locked_at = new Date().toISOString(); }
  if (closingNow) upd.close_reason = 'manual';
  // A pending limit order keeps its status unless explicitly changed
  if (cur.status === 'PENDING' && patch.status === undefined) upd.status = 'PENDING';
  const { data, error } = await sb.from('trades').update(upd).eq('id', id).select(TRADE_COLUMNS).single();
  if (error) {
    if (error.code === 'P0001') {
      after(() => sb.from('user_activity_logs').insert({ user_id: user.id, event_type: 'locked_edit_attempt', pair: cur.pair, trade_id: id, metadata: {} }));
    }
    throw error;
  }
  if (patch.note !== undefined && patch.note !== cur.note) after(() => backfillVectors({ ...data, user_id: user.id }));
  return ok({ trade: normalizeTrade(data) });
});

export const DELETE = route(async (req: Request, { params }: Ctx) => {
  const { sb, user } = await requireUser(req);
  const { id } = await params;
  const { data: cur } = await sb.from('trades').select('screenshot_paths,status,pnl').eq('id', uuid(id)).maybeSingle();
  const { error } = await sb.from('trades').delete().eq('id', id);
  if (error) throw error;
  // The balance keeps the result of a deleted closed trade: its PnL moves into the starting balance
  const pnl = cur?.status === 'CLOSED' ? Number(cur.pnl ?? 0) : 0;
  let balance: number | null = null;
  if (pnl && Number.isFinite(pnl)) {
    const { data: prof } = await sb.from('profiles').select('manual_balance').eq('id', user.id).single();
    if (prof) {
      balance = Math.round((Number(prof.manual_balance) + pnl) * 100) / 100;
      await sb.from('profiles').update({ manual_balance: balance }).eq('id', user.id);
    }
  }
  if (cur?.screenshot_paths?.length) await sb.storage.from('trade-media').remove(cur.screenshot_paths);
  return ok({ deleted: true, manual_balance: balance });
});
