/** Санҷиши зиндаи агенти AI (танҳо вақте ки LIVE_AI=1 ва AI_API_KEY ҳаст) */
import { describe, it, expect } from 'vitest';
import { streamChat, type ChatMessage, type ToolDef } from '@/lib/ai/provider';
import { embed } from '@/lib/ai/embeddings';

const live = process.env.LIVE_AI === '1' && !!process.env.AI_API_KEY;
const tool: ToolDef = { type: 'function', function: { name: 'get_day_breakdown', description: 'Тафсилоти савдоҳои як рӯз', parameters: { type: 'object', properties: { date_iso: { type: 'string' } }, required: ['date_iso'] } } };

describe.skipIf(!live)('AI live (Gemini)', () => {
  it('tool-call → натиҷа → ҷавоби тоҷикӣ бо thought_signature', async () => {
    const msgs: ChatMessage[] = [
      { role: 'system', content: 'Шумо таҳлилгари журнали савдо ҳастед. Танҳо ба забони тоҷикӣ, кӯтоҳ ҷавоб диҳед. Рақамҳоро танҳо аз натиҷаи абзор гиред.' },
      { role: 'user', content: 'Савдоҳои 2026-11-30-ро таҳлил кун' },
    ];
    const r1 = await streamChat({ messages: msgs, tools: [tool], toolChoice: 'required' });
    expect(r1.toolCalls[0]?.function.name).toBe('get_day_breakdown');
    msgs.push({ role: 'assistant', content: r1.content || null, tool_calls: r1.toolCalls });
    msgs.push({ role: 'tool', tool_call_id: r1.toolCalls[0]!.id, content: JSON.stringify({ date: '2026-11-30', pnl: 366, trades: [{ pair: 'XAUUSD', direction: 'BUY', pnl: 510, mood: 'Ором' }, { pair: 'XAUUSD', direction: 'SELL', pnl: -144, mood: 'Шитобкор' }] }) });
    let streamed = '';
    const r2 = await streamChat({ messages: msgs, tools: [tool], onDelta: (d) => { streamed += d; } });
    console.log('AI:', r2.content);
    expect(r2.content.length).toBeGreaterThan(10);
    expect(streamed).toBe(r2.content);
    expect(/[ҳҷӣӯқғ]|савдо|зарар|фоида/i.test(r2.content)).toBe(true);
    expect(r2.content).toMatch(/366|510|144/);
  }, 120_000);

  it('embedding 1536', async () => {
    const v = await embed('Тозакунии ликвиднокии Осиё ва бозгашт ба FVG');
    expect(v?.length).toBe(1536);
  }, 60_000);
});
