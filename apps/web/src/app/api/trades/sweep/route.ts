/** POST /api/trades/sweep — check the current user's open/pending trades right now */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { sweep } from '@/lib/sweep';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 30;

export const POST = route(async (req: Request) => {
  const { user } = await requireUser(req);
  return ok(await sweep(user.id, 20_000));
});
