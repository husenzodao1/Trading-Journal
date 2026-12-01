/** Ёрирасонҳои HTTP: ҷавобҳои JSON, хатогиҳои тоҷикӣ, санҷиши Zod */
import { NextResponse } from 'next/server';
import type { ZodTypeAny, output } from 'zod';

export class HttpError extends Error {
  constructor(public status: number, message: string, public code?: string) { super(message); }
}

export const ok = <T>(data: T, init?: ResponseInit) => NextResponse.json(data, init);

export function fail(e: unknown) {
  if (e instanceof HttpError) return NextResponse.json({ error: e.message, code: e.code }, { status: e.status });
  const pg = e as { code?: string; message?: string };
  if (pg?.code === 'P0001') return NextResponse.json({ error: pg.message || 'Таърихи рӯзҳои гузашта тағйирнопазир аст', code: 'immutable' }, { status: 409 });
  if (pg?.code === '23505') return NextResponse.json({ error: 'Ин сабт аллакай вуҷуд дорад', code: 'duplicate' }, { status: 409 });
  console.error('[api]', e);
  return NextResponse.json({ error: 'Хатои дохилии сервер' }, { status: 500 });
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
  return async (...a: A) => { try { return await fn(...a); } catch (e) { return fail(e); } };
}
