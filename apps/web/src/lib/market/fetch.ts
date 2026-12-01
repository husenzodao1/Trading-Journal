/** fetch бо timeout ва User-Agent (Yahoo бе он рад мекунад) */
export async function fetchJson<T>(url: string, opts: { timeoutMs?: number; headers?: Record<string, string> } = {}): Promise<T> {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), opts.timeoutMs ?? 8000);
  try {
    const res = await fetch(url, {
      signal: ctrl.signal,
      cache: 'no-store',
      headers: { 'User-Agent': 'Mozilla/5.0 (compatible; TradeJournal/1.0)', Accept: 'application/json', ...opts.headers },
    });
    if (!res.ok) throw new Error(`HTTP ${res.status} ${url.split('?')[0]}`);
    return (await res.json()) as T;
  } finally {
    clearTimeout(timer);
  }
}
