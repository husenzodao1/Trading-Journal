/** Тегҳо / ҳолатҳои равонӣ / қоидаҳои интизом-и корбар */
import { ok, parseBody, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TaxonomySchema } from '@tj/shared';

export const GET = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const { data, error } = await sb.from('user_taxonomies').select('id,type,label,sort_order').order('sort_order');
  if (error) throw error;
  return ok({ items: data });
});

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const body = await parseBody(req, TaxonomySchema);
  const label = body.type === 'tag' && !body.label.startsWith('#') ? `#${body.label}` : body.label;
  const { data, error } = await sb.from('user_taxonomies').upsert({ user_id: user.id, type: body.type, label, sort_order: 100 }, { onConflict: 'user_id,type,label' }).select('id,type,label,sort_order').single();
  if (error) throw error;
  return ok({ item: data }, { status: 201 });
});

export const DELETE = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const id = new URL(req.url).searchParams.get('id');
  if (!id) throw new HttpError(422, 'id лозим аст');
  const { error } = await sb.from('user_taxonomies').delete().eq('id', id);
  if (error) throw error;
  return ok({ deleted: true });
});
