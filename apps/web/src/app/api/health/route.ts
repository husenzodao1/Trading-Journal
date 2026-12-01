/** Санҷиши саломатӣ: база, крипто (OKX/Gate.io), Yahoo, AI (бе ошкор кардани калидҳо) */
import { ok } from '@/lib/http';
import { serverClient, srv } from '@/lib/supabase/server';
import { cryptoTicker } from '@/lib/market/crypto';
import { yahooQuote } from '@/lib/market/yahoo';
import { aiConfig } from '@/lib/env';
import { pingAI } from '@/lib/ai/provider';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 60;

const REQUIRED = ['NEXT_PUBLIC_SUPABASE_URL', 'NEXT_PUBLIC_SUPABASE_ANON_KEY', 'SERVER_RPC_SECRET', 'AI_API_KEY'] as const;

export async function GET(req: Request) {
  const t = async (fn: () => Promise<unknown>) => { try { await fn(); return true; } catch { return false; } };
  const [db, server_rpc, crypto, yahoo] = await Promise.all([
    t(async () => { const r = await serverClient().from('instrument_catalog').select('symbol', { head: true, count: 'exact' }); if (r.error) throw r.error; }),
    t(() => srv('srv_upsert_candles', { p_rows: [] })),
    t(() => cryptoTicker('BTC-USDT-SWAP')),
    t(() => yahooQuote('GC=F')),
  ]);
  const ai = aiConfig();
  // Санҷиши зиндаи AI танҳо бо CRON_SECRET (то токенҳо беҳуда сарф нашаванд)
  const deep = !!process.env.CRON_SECRET && req.headers.get('authorization') === `Bearer ${process.env.CRON_SECRET}`;
  const aiLive = deep && ai ? await pingAI() : undefined;
  return ok({
    ok: db && server_rpc && crypto && yahoo,
    db, server_rpc, crypto, yahoo,
    ai: ai ? { provider: ai.provider, model: ai.model, live: aiLive } : null,
    missing_env: REQUIRED.filter((k) => !process.env[k]),
    region: process.env.VERCEL_REGION ?? 'local',
    time: new Date().toISOString(),
  });
}
