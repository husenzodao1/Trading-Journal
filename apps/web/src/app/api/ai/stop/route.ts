/** POST /api/ai/stop { conversation_id } — қатъ кардани ҷавоби AI (дар фон низ) */
import { z } from 'zod';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const POST = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const { conversation_id } = await parseBody(req, z.object({ conversation_id: z.string().uuid() }));
  await sb.from('ai_conversations').update({ status: 'stopping' }).eq('id', conversation_id).eq('status', 'generating');
  return ok({ stopping: true });
});
