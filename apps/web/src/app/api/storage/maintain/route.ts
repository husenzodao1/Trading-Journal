/** GET /api/storage/maintain — Vercel Cron (рӯзе 1 бор): ҳангоми ≥ 80% маълумоти дубора-гирифташавандаро тоза мекунад */
import { ok, route, HttpError } from '@/lib/http';
import { adminClient } from '@/lib/supabase/server';

export const dynamic = 'force-dynamic';

export const GET = route(async (req: Request) => {
  const secret = process.env.CRON_SECRET;
  if (!secret || req.headers.get('authorization') !== `Bearer ${secret}`) throw new HttpError(401, 'Unauthorized');
  const admin = adminClient();
  const { data: status, error } = await admin.rpc('storage_status');
  if (error) throw error;
  if (status.level === 'ok') return ok({ status, pruned: null });
  const { data: pruned } = await admin.rpc('prune_regenerable_data', { p_max_rows: 100000 });
  const { data: after } = await admin.rpc('storage_status');
  return ok({ before: status, pruned, after });
});
