/** POST /api/media/sign { paths } — URL-ҳои имзошуда барои скриншотҳои хусусӣ (1 соат) */
import { z } from 'zod';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

const Schema = z.object({ paths: z.array(z.string().max(300)).max(50) });

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const { paths } = await parseBody(req, Schema);
  const own = paths.filter((p) => p.startsWith(`${user.id}/`));
  if (!own.length) return ok({ urls: {} });
  const { data, error } = await sb.storage.from('trade-media').createSignedUrls(own, 3600);
  if (error) throw error;
  return ok({ urls: Object.fromEntries((data ?? []).filter((d) => d.signedUrl).map((d) => [d.path, d.signedUrl])) });
});
