/** GET /api/ai/conversations/:id — паёмҳо; PATCH — ном; DELETE — нест кардан */
import { z } from 'zod';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

type Ctx = { params: Promise<{ id: string }> };

export const GET = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const { data, error } = await sb.from('ai_messages').select('id,role,content,attachments,ui_blocks,created_at').eq('conversation_id', id).in('role', ['user', 'assistant']).order('created_at');
  if (error) throw error;
  return ok({ messages: data });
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
