/**
 * Адаптери универсалии LLM (OpenAI-compatible /chat/completions):
 * OpenAI, OpenRouter, Gemini (openai endpoint), Anthropic (openai compat), Groq ва ғ.
 * Streaming + ҷамъ кардани tool_calls аз delta-ҳо.
 */
import 'server-only';
import { aiConfig } from '../env';

export type ChatContent = string | Array<{ type: 'text'; text: string } | { type: 'image_url'; image_url: { url: string } }>;
export interface ChatMessage {
  role: 'system' | 'user' | 'assistant' | 'tool';
  content: ChatContent | null;
  tool_calls?: ToolCall[];
  tool_call_id?: string;
  name?: string;
}
export interface ToolCall { id: string; type: 'function'; function: { name: string; arguments: string } }
export interface ToolDef { type: 'function'; function: { name: string; description: string; parameters: Record<string, unknown> } }

export class AIUnavailableError extends Error {}

export async function streamChat(opts: {
  messages: ChatMessage[];
  tools?: ToolDef[];
  toolChoice?: 'auto' | 'required' | 'none';
  signal?: AbortSignal;
  onDelta?: (text: string) => void;
  maxTokens?: number;
}): Promise<{ content: string; toolCalls: ToolCall[]; finish: string }> {
  const cfg = aiConfig();
  if (!cfg) throw new AIUnavailableError('AI_API_KEY танзим нашудааст');
  const body: Record<string, unknown> = {
    model: cfg.model,
    messages: opts.messages,
    stream: true,
    temperature: 0.2,
    max_tokens: opts.maxTokens ?? 1600,
  };
  if (opts.tools?.length) { body.tools = opts.tools; body.tool_choice = opts.toolChoice ?? 'auto'; }

  const res = await fetch(`${cfg.baseUrl}/chat/completions`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${cfg.apiKey}`, ...cfg.extraHeaders },
    body: JSON.stringify(body),
    signal: opts.signal,
  });
  if (!res.ok || !res.body) {
    const txt = await res.text().catch(() => '');
    throw new Error(`AI ${res.status}: ${txt.slice(0, 300)}`);
  }

  const reader = res.body.getReader();
  const dec = new TextDecoder();
  let buf = '', content = '', finish = '';
  const calls = new Map<number, ToolCall>();

  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buf += dec.decode(value, { stream: true });
    let idx: number;
    while ((idx = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, idx).trim();
      buf = buf.slice(idx + 1);
      if (!line.startsWith('data:')) continue;
      const payload = line.slice(5).trim();
      if (payload === '[DONE]') continue;
      let j: { choices?: Array<{ delta?: { content?: string | null; tool_calls?: Array<{ index?: number; id?: string; function?: { name?: string; arguments?: string } }> }; finish_reason?: string | null }> };
      try { j = JSON.parse(payload); } catch { continue; }
      const ch = j.choices?.[0];
      if (!ch) continue;
      if (ch.finish_reason) finish = ch.finish_reason;
      const d = ch.delta;
      if (d?.content) { content += d.content; opts.onDelta?.(d.content); }
      for (const tc of d?.tool_calls ?? []) {
        const i = tc.index ?? 0;
        const cur = calls.get(i) ?? { id: tc.id || `call_${i}_${Date.now()}`, type: 'function' as const, function: { name: '', arguments: '' } };
        if (tc.id) cur.id = tc.id;
        if (tc.function?.name) cur.function.name += tc.function.name;
        if (tc.function?.arguments) cur.function.arguments += tc.function.arguments;
        calls.set(i, cur);
      }
    }
  }
  return { content, toolCalls: [...calls.values()].filter((c) => c.function.name), finish };
}

/** Санҷиши зинда (verify-credentials ва /api/health) */
export async function pingAI(): Promise<{ ok: boolean; model?: string; provider?: string; sample?: string; error?: string }> {
  const cfg = aiConfig();
  if (!cfg) return { ok: false, error: 'AI_API_KEY нест' };
  try {
    const r = await streamChat({ messages: [{ role: 'user', content: 'Танҳо як калимаи тоҷикӣ нависед: салом' }], maxTokens: 20, signal: AbortSignal.timeout(30000) });
    return { ok: r.content.length > 0, model: cfg.model, provider: cfg.provider, sample: r.content.slice(0, 40) };
  } catch (e) {
    return { ok: false, model: cfg.model, provider: cfg.provider, error: (e as Error).message };
  }
}
