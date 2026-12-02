/** GET /api/notes — free day notes; POST — create */
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { NoteSchema } from '@/lib/notes';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';

export const GET = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const { data, error } = await sb.from('notes').select('*').order('day', { ascending: false }).order('created_at', { ascending: false }).limit(2000);
  if (error) throw error;
  return ok({ notes: data ?? [] });
});

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const body = await parseBody(req, NoteSchema);
  const { data, error } = await sb.from('notes').insert({ ...body, user_id: user.id }).select('*').single();
  if (error) throw error;
  return ok({ note: data }, { status: 201 });
});
