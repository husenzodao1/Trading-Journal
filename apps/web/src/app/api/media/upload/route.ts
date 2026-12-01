/** POST /api/media/upload (multipart: file, trade_id?) — скриншот ба сабадаи хусусӣ; бармегардонад path */
import { ok, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const preferredRegion = 'fra1';
const TYPES = new Set(['image/png', 'image/jpeg', 'image/webp']);

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const form = await req.formData().catch(() => null);
  const file = form?.get('file');
  if (!(file instanceof File)) throw new HttpError(422, 'Файл нест');
  if (!TYPES.has(file.type)) throw new HttpError(422, 'Танҳо PNG, JPEG ё WEBP');
  if (file.size > 5 * 1024 * 1024) throw new HttpError(413, 'Файл аз 5MB калон аст');
  const tradeId = String(form?.get('trade_id') ?? '');
  const folder = /^[0-9a-f-]{36}$/i.test(tradeId) ? tradeId : 'new';
  const ext = file.type === 'image/png' ? 'png' : file.type === 'image/jpeg' ? 'jpg' : 'webp';
  const path = `${user.id}/${folder}/${crypto.randomUUID()}.${ext}`;
  const { error } = await sb.storage.from('trade-media').upload(path, await file.arrayBuffer(), { contentType: file.type, upsert: false });
  if (error) throw new HttpError(500, 'Боркунии расм иҷро нашуд');
  return ok({ path });
});
