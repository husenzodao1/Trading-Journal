/** GET /api/ai/conversations/:id — паёмҳо; PATCH — ном; DELETE — нест кардан */
import { z } from 'zod';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

type Ctx = { params: Promise<{ id: string }> };

export const GET = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const [{ data, error }, { data: conv }] = await Promise.all([
    sb.from('ai_messages').select('id,role,content,attachments,ui_blocks,status,created_at').eq('conversation_id', id).in('role', ['user', 'assistant']).order('created_at'),
    sb.from('ai_conversations').select('status').eq('id', id).maybeSingle(),
  ]);
  if (error) throw error;
  await sb.from('ai_conversations').update({ last_read_at: new Date(Date.now() + 1000).toISOString() }).eq('id', id); // хонда шуд
  return ok({ messages: data, status: conv?.status ?? 'idle' });
});

export const PATCH = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const body = await parseBody(req, z.object({ title: z.string().min(1).max(80).optional(), category: z.enum(['Таҳлил', 'Равонӣ', 'Стратегия']).optional() }));
  const { error } = await sb.from('ai_conversations').update(body).eq('id', id);
  if (error) throw error;
  return ok({ updated: true });
});

export const DELETE = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const { error } = await sb.from('ai_conversations').delete().eq('id', id);
  if (error) throw error;
  return ok({ deleted: true });
});
