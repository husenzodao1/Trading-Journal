/** POST /api/profile/sync-key — калиди нави MT5 Sync (танҳо як бор нишон дода мешавад; дар база SHA-256) */
import { createHash, randomBytes } from 'node:crypto';
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const key = `tjs_${randomBytes(24).toString('base64url')}`;
  const hash = createHash('sha256').update(key).digest('hex');
  const { error } = await sb.from('profiles').update({ sync_api_key_hash: hash }).eq('id', user.id);
  if (error) throw error;
  return ok({ key });
});

export const DELETE = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  await sb.from('profiles').update({ sync_api_key_hash: null }).eq('id', user.id);
  return ok({ revoked: true });
});
