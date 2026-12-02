/** PATCH / DELETE /api/notes/:id */
import { ok, parseBody, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { NoteSchema } from '@/lib/notes';

export const dynamic = 'force-dynamic';
type Ctx = { params: Promise<{ id: string }> };
const uuid = (id: string) => { if (!/^[0-9a-f-]{36}$/i.test(id)) throw new HttpError(422, 'Invalid ID'); return id; };

export const PATCH = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const body = await parseBody(req, NoteSchema.partial());
  const { data, error } = await sb.from('notes').update({ ...body, updated_at: new Date().toISOString() }).eq('id', uuid(id)).select('*').single();
  if (error) throw error;
  return ok({ note: data });
});

export const DELETE = route(async (req: Request, { params }: Ctx) => {
  const { sb } = await requireUser(req);
  const { id } = await params;
  const { data: cur } = await sb.from('notes').select('screenshot_paths').eq('id', uuid(id)).maybeSingle();
  const { error } = await sb.from('notes').delete().eq('id', id);
  if (error) throw error;
  if (cur?.screenshot_paths?.length) await sb.storage.from('trade-media').remove(cur.screenshot_paths);
  return ok({ deleted: true });
});
