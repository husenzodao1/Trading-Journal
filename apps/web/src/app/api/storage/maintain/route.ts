/** GET /api/storage/maintain — Vercel Cron (рӯзе 1 бор): ҳангоми ≥ 80% маълумоти дубора-гирифташавандаро тоза мекунад */
import { ok, route, HttpError } from '@/lib/http';
import { srv } from '@/lib/supabase/server';

export const dynamic = 'force-dynamic';

export const GET = route(async (req: Request) => {
  const secret = process.env.CRON_SECRET;
  if (!secret || req.headers.get('authorization') !== `Bearer ${secret}`) throw new HttpError(401, 'Unauthorized');
  return ok(await srv('srv_maintain', { p_max_rows: 100000 }));
});
