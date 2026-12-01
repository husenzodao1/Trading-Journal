/** GET /api/export?format=json|csv — экспорти пурраи маълумот */
import { route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TRADE_COLUMNS, normalizeTrade } from '@/lib/trades';

export const dynamic = 'force-dynamic';

const CSV_COLS = ['id', 'pair', 'direction', 'timeframe', 'opened_at', 'closed_at', 'entry_price', 'exit_price', 'sl', 'tp', 'lot', 'leverage', 'margin', 'commission', 'swap', 'pnl', 'rr', 'session', 'mood', 'tags', 'discipline_score', 'note', 'source', 'is_locked'] as const;
const esc = (v: unknown) => { const s = Array.isArray(v) ? v.join(' ') : v == null ? '' : String(v); return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s; };

export const GET = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const format = new URL(req.url).searchParams.get('format') === 'csv' ? 'csv' : 'json';
  const [{ data: trades }, { data: profile }, { data: tax }, { data: off }] = await Promise.all([
    sb.from('trades').select(TRADE_COLUMNS).order('opened_at'),
    sb.from('profiles').select('manual_balance,daily_loss_limit_pct,default_leverage,default_pair,pinned_symbols,timezone').eq('id', user.id).single(),
    sb.from('user_taxonomies').select('type,label,sort_order'),
    sb.from('offloaded_trades').select('*'),
  ]);
  const list = (trades ?? []).map(normalizeTrade);
  const stamp = new Date().toISOString().slice(0, 10);
  if (format === 'csv') {
    const rows = [CSV_COLS.join(','), ...list.map((t) => CSV_COLS.map((c) => esc((t as Record<string, unknown>)[c])).join(','))];
    return new Response('﻿' + rows.join('\n'), { headers: { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': `attachment; filename="journal-${stamp}.csv"` } });
  }
  const json = JSON.stringify({ version: 1, exported_at: new Date().toISOString(), profile, taxonomies: tax, trades: list, offloaded: off ?? [] }, null, 2);
  return new Response(json, { headers: { 'Content-Type': 'application/json; charset=utf-8', 'Content-Disposition': `attachment; filename="journal-${stamp}.json"` } });
});
