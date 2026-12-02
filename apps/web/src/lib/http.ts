/** HTTP helpers: JSON responses, localized errors (RU / EN by request language), Zod validation */
import { NextResponse } from 'next/server';
import type { ZodTypeAny, output } from 'zod';
import { RU } from './i18n.ru';
import RU_EN from '../../../../i18n/ru-en.json';

const EN = RU_EN as Record<string, string>;
/** Error texts are authored as keys (legacy Tajik or Russian) → Russian or English for the caller */
export function localize(msg: string, lang: 'ru' | 'en'): string {
  const m = /^(.*?)(:\s.*)?$/.exec(msg); // «Field invalid: x» → translate the prefix, keep the detail
  const head = m?.[1] ?? msg, tail = m?.[2] ?? '';
  const r = RU[head] ?? RU[msg] ?? (/[ҳқҷӯӣғ]/i.test(head) ? null : head);
  if (r == null) return msg;
  return (lang === 'en' ? EN[r] ?? r : r) + (RU[msg] ? '' : tail);
}
const langOf = (req: unknown): 'ru' | 'en' => {
  const h = req instanceof Request ? (req.headers.get('x-lang') ?? req.headers.get('accept-language') ?? '') : '';
  return /^en/i.test(h) ? 'en' : 'ru';
};

export class HttpError extends Error {
  constructor(public status: number, message: string, public code?: string) { super(message); }
}

export const ok = <T>(data: T, init?: ResponseInit) => NextResponse.json(data, init);

export function fail(e: unknown, lang: 'ru' | 'en' = 'ru') {
  const L = (m: string) => localize(m, lang);
  if (e instanceof HttpError) return NextResponse.json({ error: L(e.message), code: e.code }, { status: e.status });
  const pg = e as { code?: string; message?: string };
  if (pg?.code === 'P0001') return NextResponse.json({ error: L('Таърихи рӯзҳои гузашта тағйирнопазир аст'), code: 'immutable' }, { status: 409 });
  if (pg?.code === '23505') return NextResponse.json({ error: L('Ин сабт аллакай вуҷуд дорад'), code: 'duplicate' }, { status: 409 });
  console.error('[api]', e);
  return NextResponse.json({ error: L('Хатои дохилии сервер') }, { status: 500 });
}

export async function parseBody<S extends ZodTypeAny>(req: Request, schema: S): Promise<output<S>> {
  let raw: unknown;
  try { raw = await req.json(); } catch { throw new HttpError(400, 'Маълумоти нодуруст (JSON)'); }
  const r = schema.safeParse(raw);
  if (!r.success) {
    const first = r.error.issues[0];
    throw new HttpError(422, `Майдони нодуруст: ${first?.path.join('.') || '—'}`, 'validation');
  }
  return r.data;
}

export function route<A extends unknown[]>(fn: (...a: A) => Promise<Response>) {
  return async (...a: A) => { try { return await fn(...a); } catch (e) { return fail(e, langOf(a[0])); } };
}
