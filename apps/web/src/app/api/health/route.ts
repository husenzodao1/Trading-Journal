/** Санҷиши саломатӣ: база, Bybit Linear, Yahoo, AI (бе ошкор кардани калидҳо) */
import { ok } from '@/lib/http';
import { adminClient } from '@/lib/supabase/server';
import { bybitTicker } from '@/lib/market/bybit';
import { yahooQuote } from '@/lib/market/yahoo';
import { aiConfig } from '@/lib/env';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';

export async function GET() {
  const t = (p: Promise<unknown>) => p.then(() => true).catch(() => false);
  const [db, bybit, yahoo] = await Promise.all([
    t(Promise.resolve(adminClient().from('instrument_catalog').select('symbol', { head: true, count: 'exact' })).then((r) => { if (r.error) throw r.error; })),
    t(bybitTicker('BTCUSDT')),
    t(yahooQuote('GC=F')),
  ]);
  const ai = aiConfig();
  return ok({ ok: db, db, bybit, yahoo, ai: ai ? { provider: ai.provider, model: ai.model } : null, region: process.env.VERCEL_REGION ?? 'local', time: new Date().toISOString() });
}
