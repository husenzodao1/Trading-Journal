'use client';
/** fetch бо JWT-и Supabase, хатогиҳои тоҷикӣ ва хонандаи SSE */
import { sb } from './supabase';

export class ApiError extends Error { constructor(public status: number, message: string, public code?: string) { super(message); } }

async function token(): Promise<string> {
  const { data } = await sb().auth.getSession();
  if (!data.session) throw new ApiError(401, 'Ворид нашудаед');
  return data.session.access_token;
}

export async function api<T>(path: string, init: RequestInit & { json?: unknown } = {}): Promise<T> {
  const headers: Record<string, string> = { Authorization: `Bearer ${await token()}`, ...(init.headers as Record<string, string> | undefined) };
  let body = init.body;
  if (init.json !== undefined) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(init.json); }
  let res: Response;
  try { res = await fetch(path, { ...init, headers, body }); }
  catch { throw new ApiError(0, 'Пайвастшавӣ ба шабака нест'); }
  if (!res.ok) {
    const j = (await res.json().catch(() => ({}))) as { error?: string; code?: string };
    throw new ApiError(res.status, j.error ?? 'Хатогӣ рух дод', j.code);
  }
  return (await res.json()) as T;
}

export async function apiBlob(path: string): Promise<Blob> {
  const res = await fetch(path, { headers: { Authorization: `Bearer ${await token()}` } });
  if (!res.ok) throw new ApiError(res.status, 'Экспорт иҷро нашуд');
  return res.blob();
}

/** POST + хондани SSE (event/data) */
export async function streamSSE(path: string, json: unknown, onEvent: (event: string, data: unknown) => void, signal: AbortSignal) {
  const res = await fetch(path, {
    method: 'POST', signal,
    headers: { Authorization: `Bearer ${await token()}`, 'Content-Type': 'application/json', Accept: 'text/event-stream' },
    body: JSON.stringify(json),
  });
  if (!res.ok || !res.body) {
    const j = (await res.json().catch(() => ({}))) as { error?: string };
    throw new ApiError(res.status, j.error ?? 'AI ҷавоб надод');
  }
  const reader = res.body.getReader();
  const dec = new TextDecoder();
  let buf = '';
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buf += dec.decode(value, { stream: true });
    let i: number;
    while ((i = buf.indexOf('\n\n')) >= 0) {
      const chunk = buf.slice(0, i); buf = buf.slice(i + 2);
      let ev = 'message', data = '';
      for (const line of chunk.split('\n')) {
        if (line.startsWith('event:')) ev = line.slice(6).trim();
        else if (line.startsWith('data:')) data += line.slice(5).trim();
      }
      if (data) { try { onEvent(ev, JSON.parse(data)); } catch { /* нодида */ } }
    }
  }
}
