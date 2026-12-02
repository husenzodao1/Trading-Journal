/** Боркунии ибтидоӣ: профил, таксономия, савдоҳо, хулосаҳои интиқолёфта, баланс */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TRADE_COLUMNS, normalizeTrade } from '@/lib/trades';
import { round } from '@tj/shared';
import { sweep } from '@/lib/sweep';

export const dynamic = 'force-dynamic';

export const GET = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  let { data: profile } = await sb.from('profiles').select('*').eq('id', user.id).maybeSingle();
  if (!profile) {
    const ins = await sb.from('profiles').insert({ id: user.id }).select('*').single();
    profile = ins.data;
  }
  // Before showing positions: settle SL/TP hits and limit fills (bounded in time)
  await Promise.race([sweep(user.id, 7000), new Promise((r) => setTimeout(r, 8000))]);
  const [trades, tax, off, notes] = await Promise.all([
    sb.from('trades').select(TRADE_COLUMNS).order('opened_at', { ascending: false }).limit(5000),
    sb.from('user_taxonomies').select('id,type,label,sort_order').order('sort_order'),
    sb.from('offloaded_trades').select('*').order('opened_at', { ascending: false }).limit(20000),
    sb.from('notes').select('*').order('day', { ascending: false }).limit(2000),
  ]);
  if (trades.error) throw trades.error;
  const list = (trades.data ?? []).map(normalizeTrade);
  const closedSum = list.filter((t) => t.status === 'CLOSED').reduce((s, t) => s + Number(t.pnl), 0);
  const offSum = (off.data ?? []).reduce((s, t) => s + Number(t.pnl), 0);
  const manual = Number(profile?.manual_balance ?? 10000);
  return ok({
    profile: profile ? { ...profile, manual_balance: manual, sync_api_key_hash: undefined, has_sync_key: !!profile.sync_api_key_hash } : null,
    trades: list,
    taxonomies: tax.data ?? [],
    notes: notes.data ?? [],
    offloaded: (off.data ?? []).map((o) => ({ ...o, pnl: Number(o.pnl), rr: Number(o.rr) })),
    balance: round(manual + closedSum + offSum),
    server_time: new Date().toISOString(),
  });
});
