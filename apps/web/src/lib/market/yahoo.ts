/** Yahoo Finance (ҷамъиятӣ, бе калид): ҷустуҷӯ ва шамъҳои OHLCV */
import { fetchJson } from './fetch';
import type { Candle, YahooQuote } from '@tj/shared';

const HOSTS = ['https://query1.finance.yahoo.com', 'https://query2.finance.yahoo.com'];

async function yahoo<T>(path: string): Promise<T> {
  let lastErr: unknown;
  for (const h of HOSTS) {
    try { return await fetchJson<T>(`${h}${path}`, { timeoutMs: 8000 }); } catch (e) { lastErr = e; }
  }
  throw lastErr instanceof Error ? lastErr : new Error('Yahoo unreachable');
}

export async function yahooSearch(q: string): Promise<YahooQuote[]> {
  const r = await yahoo<{ quotes?: YahooQuote[] }>(`/v1/finance/search?q=${encodeURIComponent(q)}&quotesCount=20&newsCount=0&listsCount=0&enableFuzzyQuery=false`);
  return r.quotes ?? [];
}

interface ChartResp {
  chart: {
    result?: Array<{
      meta: { regularMarketPrice?: number; chartPreviousClose?: number; previousClose?: number; instrumentType?: string };
      timestamp?: number[];
      indicators: { quote: Array<{ open: (number | null)[]; high: (number | null)[]; low: (number | null)[]; close: (number | null)[]; volume: (number | null)[] }> };
    }>;
    error?: { description?: string } | null;
  };
}

export async function yahooChart(upstream: string, interval: string, period1: number, period2: number): Promise<{ candles: Candle[]; price?: number; prevClose?: number }> {
  const r = await yahoo<ChartResp>(`/v8/finance/chart/${encodeURIComponent(upstream)}?interval=${interval}&period1=${Math.floor(period1)}&period2=${Math.floor(period2)}&includePrePost=false&events=`);
  const res = r.chart.result?.[0];
  if (!res) throw new Error(r.chart.error?.description || 'Yahoo: no data');
  const ts = res.timestamp ?? [];
  const q = res.indicators.quote[0];
  const candles: Candle[] = [];
  if (q) {
    for (let i = 0; i < ts.length; i++) {
      const o = q.open[i], h = q.high[i], l = q.low[i], c = q.close[i];
      if (o == null || h == null || l == null || c == null) continue;
      candles.push({ time: ts[i]!, open: o, high: h, low: l, close: c, volume: q.volume[i] ?? 0 });
    }
  }
  return { candles, price: res.meta.regularMarketPrice, prevClose: res.meta.chartPreviousClose ?? res.meta.previousClose };
}

export async function yahooQuote(upstream: string) {
  const now = Math.floor(Date.now() / 1000);
  const r = await yahooChart(upstream, '1d', now - 6 * 86400, now);
  const price = r.price ?? r.candles.at(-1)?.close;
  if (price == null) throw new Error('No price');
  const prev = r.prevClose ?? r.candles.at(-2)?.close ?? price;
  return { price, changePct: prev ? ((price - prev) / prev) * 100 : 0 };
}
