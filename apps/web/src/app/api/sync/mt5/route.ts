/**
 * POST /api/sync/mt5 — синхронизатсияи ихтиёрии брокер (mt5_watcher.py / JournalSync.mq5).
 * Аутентификатсия: сарлавҳаи X-Sync-Key (дар база танҳо SHA-256 нигоҳ дошта мешавад).
 */
import { createHash } from 'node:crypto';
import { ok, parseBody, route, HttpError } from '@/lib/http';
import { adminClient } from '@/lib/supabase/server';
import { ensureInstrument, getInstrument } from '@/lib/market/catalog';
import { writeCache } from '@/lib/market/candles';
import { buildTradeRow } from '@/lib/trades';
import { Mt5SyncSchema, FEATURED_BY_SYMBOL, computeRR, round, type Instrument } from '@tj/shared';
import { normalizeBrokerSymbol, guessClass } from '@/lib/mt5';

export const preferredRegion = 'fra1';
export const maxDuration = 60;

export const POST = route(async (req: Request) => {
  const key = req.headers.get('x-sync-key') ?? '';
  if (key.length < 20) throw new HttpError(401, 'Калиди синхронизатсия нодуруст');
  const hash = createHash('sha256').update(key).digest('hex');
  const admin = adminClient();
  const { data: prof } = await admin.from('profiles').select('id,default_leverage').eq('sync_api_key_hash', hash).maybeSingle();
  if (!prof) throw new HttpError(401, 'Калиди синхронизатсия нодуруст');
  const userId = prof.id as string;
  const body = await parseBody(req, Mt5SyncSchema);

  const resolve = async (raw: string, cs?: number, digits?: number): Promise<Instrument> => {
    const sym = normalizeBrokerSymbol(raw);
    const known = FEATURED_BY_SYMBOL.get(sym) ?? (await getInstrument(sym));
    if (known) return known;
    const inst: Instrument = { symbol: sym, display_name: raw, asset_class: guessClass(sym), provider: 'mt5', upstream_symbol: raw, contract_size: cs ?? 1, decimals: digits ?? 2, is_featured: false, sort_order: 1000 };
    await ensureInstrument(inst);
    return inst;
  };

  let inserted = 0, closed = 0, skipped = 0;
  for (const t of body.trades) {
    const inst = await resolve(t.symbol, t.contract_size, t.digits);
    const ticket = `mt5:${t.ticket}`;
    const { data: existing } = await admin.from('trades').select('id,status,direction,entry_price,sl').eq('user_id', userId).eq('broker_ticket', ticket).maybeSingle();
    const net = t.profit != null ? round(t.profit + t.swap - t.commission) : undefined;

    if (existing) {
      if (existing.status === 'OPEN' && t.status === 'CLOSED' && t.exit_price != null) {
        const rr = computeRR({ direction: t.direction, entry: Number(existing.entry_price), exit: t.exit_price, sl: existing.sl == null ? null : Number(existing.sl) });
        const { error } = await admin.rpc('broker_close_trade', { p_user: userId, p_ticket: ticket, p_exit: t.exit_price, p_closed_at: new Date(t.closed_at ?? Date.now()).toISOString(), p_pnl: net ?? 0, p_rr: rr, p_commission: t.commission, p_swap: t.swap });
        if (!error) closed++;
      } else skipped++;
      continue;
    }
    const row = await buildTradeRow(userId, {
      pair: inst.symbol, direction: t.direction, timeframe: 'M15', entry_price: t.entry_price, exit_price: t.exit_price ?? null,
      sl: t.sl ?? null, tp: t.tp ?? null, lot: t.lot, leverage: t.leverage ?? prof.default_leverage ?? 500, commission: t.commission, swap: t.swap,
      status: t.status, opened_at: new Date(t.opened_at).toISOString(), closed_at: t.closed_at ? new Date(t.closed_at).toISOString() : null,
      note: '', mood: null, tags: [], discipline_rules: [], screenshot_paths: [],
    }, { broker_ticket: ticket, source: 'mt5' });
    if (net != null && t.status === 'CLOSED') row.pnl = net;
    const { error } = await admin.from('trades').insert(row);
    if (error && error.code !== '23505') throw error;
    if (!error) inserted++;
  }

  let bars = 0;
  for (const c of body.candles) {
    const inst = await resolve(c.symbol);
    const candles = c.bars.map(([time, open, high, low, close, volume]) => ({ time, open, high, low, close, volume }));
    await writeCache(inst.symbol, c.timeframe, `mt5:${userId}`, candles);
    bars += candles.length;
  }
  await admin.from('user_activity_logs').insert({ user_id: userId, event_type: 'mt5_sync', metadata: { inserted, closed, skipped, bars, account: body.account ?? null } });
  return ok({ inserted, closed, skipped, bars });
});
