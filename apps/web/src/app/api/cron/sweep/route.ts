/** POST /api/cron/sweep — called every 2 min by pg_cron (pg_net) with the server secret: auto SL/TP + limit fills */
import { timingSafeEqual } from 'node:crypto';
import { ok, route, HttpError } from '@/lib/http';
import { sweep } from '@/lib/sweep';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 60;

function authorized(req: Request) {
  const want = process.env.SERVER_RPC_SECRET ?? '';
  const got = req.headers.get('x-server-secret') ?? (req.headers.get('authorization') ?? '').replace(/^Bearer\s+/i, '');
  const cron = process.env.CRON_SECRET ?? '';
  const eq = (a: string, b: string) => a.length >= 32 && a.length === b.length && timingSafeEqual(Buffer.from(a), Buffer.from(b));
  return eq(want, got) || eq(cron, got);
}

const handler = route(async (req: Request) => {
  if (!authorized(req)) throw new HttpError(401, 'unauthorized');
  return ok(await sweep(undefined, 45_000));
});
export const POST = handler;
export const GET = handler;
