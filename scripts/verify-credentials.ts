/**
 * Санҷиши зиндаи эътимоднома ва манбаъҳо (Фазаи 7):
 *   1) AI — як completion-и воқеӣ;
 *   2) Фючерсҳои крипто — OKX USDT-SWAP (BTC, ETH, ҷустуҷӯи 500+) ва захираи Gate.io;
 *   3) Yahoo — ҷустуҷӯ ва шамъҳо: XAUUSD (GC=F), NVDA, AAPL, EURUSD, US30 (YM=F);
 *   4) Supabase — пайвастшавӣ бо service_role ва 60 асбоби пешфарз.
 * Истифода: npx tsx scripts/verify-credentials.ts [--env apps/web/.env.production.local] [--remote https://app.vercel.app]
 * Калидҳо ҳеҷ гоҳ чоп намешаванд.
 */
import { readFileSync, existsSync } from 'node:fs';
import { resolve } from 'node:path';

const args = process.argv.slice(2);
const argVal = (k: string) => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : undefined; };
const envFiles = [argVal('--env'), 'apps/web/.env.production.local', '.env.production.local', 'apps/web/.env.local'].filter(Boolean) as string[];
for (const f of envFiles) {
  const p = resolve(f);
  if (!existsSync(p)) continue;
  for (const line of readFileSync(p, 'utf8').split('\n')) {
    const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*)\s*$/);
    if (m && !process.env[m[1]!]) process.env[m[1]!] = m[2]!.replace(/^["']|["']$/g, '');
  }
}

type Result = { name: string; ok: boolean; info: string };
const results: Result[] = [];
const UA = { 'User-Agent': 'Mozilla/5.0 (compatible; TradeJournal/1.0)' };
async function check(name: string, fn: () => Promise<string>) {
  const t0 = Date.now();
  try { results.push({ name, ok: true, info: `${await fn()} (${Date.now() - t0}ms)` }); }
  catch (e) { results.push({ name, ok: false, info: (e as Error).message.slice(0, 160) }); }
}
async function j<T>(url: string, init?: RequestInit): Promise<T> {
  const r = await fetch(url, { ...init, headers: { ...UA, ...(init?.headers ?? {}) }, signal: AbortSignal.timeout(20000) });
  const txt = await r.text();
  if (!r.ok) throw new Error(`HTTP ${r.status}: ${txt.slice(0, 120)}`);
  return JSON.parse(txt) as T;
}

function detect(key: string) {
  if (key.startsWith('sk-or-')) return { p: 'openrouter', base: 'https://openrouter.ai/api/v1', model: 'openai/gpt-4.1-mini' };
  if (key.startsWith('sk-ant-')) return { p: 'anthropic', base: 'https://api.anthropic.com/v1', model: 'claude-sonnet-5-5' };
  if (key.startsWith('AIza') || key.startsWith('AQ.')) return { p: 'gemini', base: 'https://generativelanguage.googleapis.com/v1beta/openai', model: 'gemini-3.5-flash-lite' };
  if (key.startsWith('gsk_')) return { p: 'groq', base: 'https://api.groq.com/openai/v1', model: 'llama-3.3-70b-versatile' };
  return { p: 'openai', base: 'https://api.openai.com/v1', model: 'gpt-4.1-mini' };
}

async function main() {
  const remote = argVal('--remote');
  const key = process.env.AI_API_KEY?.trim();

  await check('AI completion', async () => {
    if (!key) throw new Error('AI_API_KEY нест');
    const d = detect(key);
    const base = (process.env.AI_API_BASE_URL?.trim() || d.base).replace(/\/+$/, '');
    const model = (process.env.AI_MODEL_NAME?.trim() || d.model).split(',')[0]!.trim();
    const r = await j<{ choices: Array<{ message: { content: string } }> }>(`${base}/chat/completions`, {
      method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${key}` },
      body: JSON.stringify({ model, messages: [{ role: 'user', content: 'Бо як калимаи тоҷикӣ ҷавоб диҳед: салом' }], max_tokens: 2048, ...(d.p === 'gemini' ? { reasoning_effort: 'low' } : {}) }),
    });
    return `${d.p} / ${model}: «${(r.choices[0]?.message.content ?? '').trim().slice(0, 30)}»`;
  });

  for (const s of ['BTC-USDT-SWAP', 'ETH-USDT-SWAP']) {
    await check(`OKX perp ${s}`, async () => {
      const r = await j<{ code: string; data: Array<{ last: string }> }>(`https://www.okx.com/api/v5/market/ticker?instId=${s}`);
      if (r.code !== '0') throw new Error(`code ${r.code}`);
      const k = await j<{ data: unknown[] }>(`https://www.okx.com/api/v5/market/candles?instId=${s}&bar=15m&limit=5`);
      return `нарх ${r.data[0]?.last}, шамъҳо ${k.data.length}`;
    });
  }
  await check('OKX USDT-SWAP search (500+)', async () => {
    const r = await j<{ data: Array<{ instId: string; settleCcy: string; state: string }> }>('https://www.okx.com/api/v5/public/instruments?instType=SWAP');
    const n = r.data.filter((x) => x.settleCcy === 'USDT' && x.state === 'live').length;
    if (n < 100) throw new Error(`танҳо ${n}`);
    return `${n} фючерси USDT`;
  });
  await check('Gate.io fallback', async () => {
    const r = await j<Array<{ last: string }>>('https://api.gateio.ws/api/v4/futures/usdt/tickers?contract=BTC_USDT');
    return `BTC_USDT ${r[0]?.last}`;
  });

  for (const [label, up] of [['XAUUSD', 'GC=F'], ['NVDA', 'NVDA'], ['AAPL', 'AAPL'], ['EURUSD', 'EURUSD=X'], ['US30', 'YM=F']] as const) {
    await check(`Yahoo chart ${label}`, async () => {
      const r = await j<{ chart: { result: Array<{ meta: { regularMarketPrice: number }; timestamp: number[] }> } }>(`https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(up)}?interval=15m&range=5d`);
      const res = r.chart.result[0]!;
      return `${up} нарх ${res.meta.regularMarketPrice}, ${res.timestamp?.length ?? 0} шамъ`;
    });
  }
  await check('Yahoo search', async () => {
    const r = await j<{ quotes: Array<{ symbol: string; quoteType: string }> }>('https://query1.finance.yahoo.com/v1/finance/search?q=tesla&quotesCount=5&newsCount=0');
    return r.quotes.map((q) => `${q.symbol}:${q.quoteType}`).join(', ');
  });

  if (process.env.NEXT_PUBLIC_SUPABASE_URL && process.env.SUPABASE_SERVICE_ROLE_KEY) {
    await check('Supabase catalog', async () => {
      const k = process.env.SUPABASE_SERVICE_ROLE_KEY!;
      const r = await j<Array<{ symbol: string }>>(`${process.env.NEXT_PUBLIC_SUPABASE_URL}/rest/v1/instrument_catalog?select=symbol&is_featured=eq.true`, { headers: { apikey: k, Authorization: `Bearer ${k}` } });
      if (r.length !== 60) throw new Error(`${r.length}/60 асбоб`);
      return '60/60 асбоби пешфарз';
    });
  }
  if (remote) {
    await check(`Remote /api/health (${remote})`, async () => {
      const r = await j<Record<string, unknown>>(`${remote.replace(/\/$/, '')}/api/health`);
      if (!r.db || !r.crypto || !r.yahoo) throw new Error(JSON.stringify(r));
      return `db ✓ crypto ✓ yahoo ✓ ai ${JSON.stringify(r.ai)} region ${r.region}`;
    });
  }

  console.log('\nНатиҷаи санҷиш:\n');
  for (const r of results) console.log(`${r.ok ? '✅' : '❌'} ${r.name.padEnd(32)} ${r.info}`);
  const bad = results.filter((r) => !r.ok);
  process.exit(bad.length > 0 ? 1 : 0);
}
void main();
