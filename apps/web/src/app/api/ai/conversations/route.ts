/** GET /api/ai/conversations — таърихи чатҳо */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const GET = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const { data, error } = await sb.from('ai_conversations').select('id,title,category,created_at,updated_at,status,last_message_at,last_read_at').order('updated_at', { ascending: false }).limit(300);
  if (error) throw error;
  // unread: ҷавоб баъд аз охирин хондан омадааст (нуқтаи сабз); generating: нуқтаи хокистарранги чашмакзананда
  return ok({ items: (data ?? []).map((c) => ({ id: c.id, title: c.title, category: c.category, created_at: c.created_at, updated_at: c.updated_at, status: c.status, unread: c.status === 'idle' && Date.parse(c.last_message_at) > Date.parse(c.last_read_at) })) });
});
