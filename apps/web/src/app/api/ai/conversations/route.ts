/** GET /api/ai/conversations — таърихи чатҳо */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const GET = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const { data, error } = await sb.from('ai_conversations').select('id,title,category,created_at,updated_at').order('updated_at', { ascending: false }).limit(300);
  if (error) throw error;
  return ok({ items: data });
});
