import { describe, it, expect, vi, afterEach } from 'vitest';
import { z } from 'zod';
import { normalizeBrokerSymbol, guessClass } from '@/lib/mt5';
import { tradeChecksum } from '@/lib/offload';
import { parseBody, fail, HttpError } from '@/lib/http';
import { detectAIProvider } from '@/lib/env';
import { streamChat } from '@/lib/ai/provider';
import { HISTORY_RE, categorize } from '@/lib/ai/chat';

describe('MT5 рамзҳо', () => {
  it('суффиксҳои брокер', () => {
    expect(normalizeBrokerSymbol('XAUUSD.m')).toBe('XAUUSD');
    expect(normalizeBrokerSymbol('EURUSDm')).toBe('EURUSD');
    expect(normalizeBrokerSymbol('GOLD')).toBe('XAUUSD');
    expect(normalizeBrokerSymbol('US500.cash')).toBe('SPX500');
    expect(normalizeBrokerSymbol('BTCUSDT')).toBe('BTCUSDT');
  });
  it('синфи актив', () => {
    expect(guessClass('GBPJPY')).toBe('forex');
    expect(guessClass('GER40')).toBe('index_future');
    expect(guessClass('XAUEUR')).toBe('commodity_future');
    expect(guessClass('TSLA')).toBe('stock');
  });
});

describe('checksum-и offload', () => {
  it('аз тартиби калидҳо вобаста нест', () => {
    expect(tradeChecksum({ a: 1, b: [1, 2], c: { x: 'y' } })).toBe(tradeChecksum({ c: { x: 'y' }, b: [1, 2], a: 1 }));
    expect(tradeChecksum({ a: 1 })).not.toBe(tradeChecksum({ a: 2 }));
  });
});

describe('HTTP', () => {
  it('Zod хатои 422-и тоҷикӣ', async () => {
    const req = new Request('http://x', { method: 'POST', body: JSON.stringify({ n: 'abc' }) });
    await expect(parseBody(req, z.object({ n: z.number() }))).rejects.toMatchObject({ status: 422 });
  });
  it('JSON-и вайрон 400', async () => {
    await expect(parseBody(new Request('http://x', { method: 'POST', body: '{' }), z.any())).rejects.toBeInstanceOf(HttpError);
  });
  it('P0001 → 409 тағйирнопазир', async () => {
    const r = fail({ code: 'P0001', message: 'Таърихи рӯзҳои гузашта тағйирнопазир аст' });
    expect(r.status).toBe(409);
    expect((await r.json()).code).toBe('immutable');
  });
});

describe('AI', () => {
  afterEach(() => { vi.unstubAllGlobals(); delete process.env.AI_API_KEY; });
  it('муайянкунии провайдер аз калид', () => {
    expect(detectAIProvider('sk-or-v1-x').provider).toBe('openrouter');
    expect(detectAIProvider('sk-ant-x').provider).toBe('anthropic');
    expect(detectAIProvider('AIzaXYZ').provider).toBe('gemini');
    expect(detectAIProvider('sk-proj-x').provider).toBe('openai');
  });
  it('нияти таърих ва категория', () => {
    expect(HISTORY_RE.test('Таърихи трейдҳои дирӯзаро нишон деҳ')).toBe(true);
    expect(categorize('Чаро FOMO дорам?')).toBe('Равонӣ');
    expect(categorize('Беҳтарин сетап SMC')).toBe('Стратегия');
  });
  it('SSE: matn ва tool_calls ҷамъ мешаванд', async () => {
    process.env.AI_API_KEY = 'sk-test';
    const chunks = [
      'data: {"choices":[{"delta":{"content":"Са"}}]}\n',
      'data: {"choices":[{"delta":{"content":"лом"}}]}\n',
      'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"c1","function":{"name":"get_day_","arguments":"{\\"date"}}]}}]}\n',
      'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"breakdown","arguments":"_iso\\":\\"2026-11-30\\"}"}}]},"finish_reason":"tool_calls"}]}\n',
      'data: [DONE]\n',
    ];
    vi.stubGlobal('fetch', vi.fn(async () => new Response(new ReadableStream({ start(c) { for (const x of chunks) c.enqueue(new TextEncoder().encode(x)); c.close(); } }), { status: 200 })));
    const deltas: string[] = [];
    const r = await streamChat({ messages: [{ role: 'user', content: 'x' }], onDelta: (d) => deltas.push(d) });
    expect(r.content).toBe('Салом');
    expect(deltas).toEqual(['Са', 'лом']);
    expect(r.toolCalls[0]!.function.name).toBe('get_day_breakdown');
    expect(JSON.parse(r.toolCalls[0]!.function.arguments)).toEqual({ date_iso: '2026-11-30' });
    expect(r.finish).toBe('tool_calls');
  });
});
