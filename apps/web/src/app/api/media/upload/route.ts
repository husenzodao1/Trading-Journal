/** POST /api/media/upload (multipart: file, trade_id?) — скриншот ба сабадаи хусусӣ; бармегардонад path */
import { ok, route, HttpError } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const preferredRegion = 'fra1';
const TYPES = new Set(['image/png', 'image/jpeg', 'image/webp']);

/** Robust multipart: some clients (Ktor on Android) send unquoted `name=file`, which Node's parser rejects */
async function readForm(req: Request): Promise<FormData | null> {
  const ct = req.headers.get('content-type') ?? '';
  const raw = Buffer.from(await req.arrayBuffer());
  const parse = (b: Buffer) => new Request('http://local/', { method: 'POST', body: new Uint8Array(b), headers: { 'content-type': ct } }).formData();
  try { return await parse(raw); } catch { /* fall through */ }
  try { return await parse(Buffer.from(raw.toString('latin1').replace(/(Content-Disposition: form-data; name=)([^";\r\n]+)/gi, '$1"$2"'), 'latin1')); } catch { return null; }
}
/** Detect the real image type from magic bytes when the client did not send one */
function sniff(b: Uint8Array): string | null {
  if (b[0] === 0x89 && b[1] === 0x50) return 'image/png';
  if (b[0] === 0xff && b[1] === 0xd8) return 'image/jpeg';
  if (b[0] === 0x52 && b[1] === 0x49 && b[8] === 0x57 && b[9] === 0x45) return 'image/webp';
  return null;
}

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const form = await readForm(req);
  const file = form?.get('file');
  if (!(file instanceof Blob)) throw new HttpError(422, 'Файл нест');
  const bytes = new Uint8Array(await file.arrayBuffer());
  const type = TYPES.has(file.type) ? file.type : sniff(bytes);
  if (!type) throw new HttpError(422, 'Танҳо PNG, JPEG ё WEBP');
  if (bytes.byteLength > 8 * 1024 * 1024) throw new HttpError(413, 'Файл аз 5MB калон аст');
  const tradeId = String(form?.get('trade_id') ?? '');
  const folder = /^[0-9a-f-]{36}$/i.test(tradeId) ? tradeId : 'new';
  const ext = type === 'image/png' ? 'png' : type === 'image/jpeg' ? 'jpg' : 'webp';
  const path = `${user.id}/${folder}/${crypto.randomUUID()}.${ext}`;
  const { error } = await sb.storage.from('trade-media').upload(path, bytes, { contentType: type, upsert: false });
  if (error) throw new HttpError(500, 'Боркунии расм иҷро нашуд');
  return ok({ path });
});
