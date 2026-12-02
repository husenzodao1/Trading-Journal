'use client';
import { authHeaders } from './auth';
/** Телеметрияи рафтор: навбат + ирсоли бастаӣ (ҳар 10с ё ҳангоми пинҳон шудани саҳифа) */

type Ev = { event_type: string; pair?: string | null; trade_id?: string | null; metadata?: Record<string, unknown>; created_at: string };
const queue: Ev[] = [];
let timer: ReturnType<typeof setInterval> | null = null;

export function track(event_type: string, data: { pair?: string | null; trade_id?: string | null; metadata?: Record<string, unknown> } = {}) {
  queue.push({ event_type, pair: data.pair ?? null, trade_id: data.trade_id ?? null, metadata: data.metadata ?? {}, created_at: new Date().toISOString() });
  if (queue.length >= 50) void flush();
  if (!timer && typeof window !== 'undefined') {
    timer = setInterval(() => void flush(), 10_000);
    document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden') void flush(true); });
  }
}

export async function flush(keepalive = false) {
  if (!queue.length) return;
  const events = queue.splice(0, 100);
  try {
    await fetch('/api/telemetry', { method: 'POST', keepalive, headers: { ...(await authHeaders()), 'Content-Type': 'application/json' }, body: JSON.stringify({ events }) });
  } catch { queue.unshift(...events.slice(0, 50)); }
}
