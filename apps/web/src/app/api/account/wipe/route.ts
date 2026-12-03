/** POST /api/account/wipe { confirm: "DELETE" } — removes all trades, notes, chats, archive and screenshots of the user */
import { z } from 'zod';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser, srv } from '@/lib/supabase/server';

export const dynamic = 'force-dynamic';
export const maxDuration = 60;

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  await parseBody(req, z.object({ confirm: z.literal('DELETE') }));
  // Screenshots: <user>/<folder>/<file>
  try {
    const { data: folders } = await sb.storage.from('trade-media').list(user.id, { limit: 1000 });
    for (const f of folders ?? []) {
      const { data: files } = await sb.storage.from('trade-media').list(`${user.id}/${f.name}`, { limit: 1000 });
      const paths = (files ?? []).map((x) => `${user.id}/${f.name}/${x.name}`);
      if (paths.length) await sb.storage.from('trade-media').remove(paths);
    }
  } catch (e) { console.warn('[wipe] storage', (e as Error).message); }
  const r = await srv<Record<string, number>>('srv_wipe_user', { p_user: user.id });
  return ok({ wiped: r });
});
