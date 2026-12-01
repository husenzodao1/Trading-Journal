/**
 * Тағйирёбандаҳои муҳит (танҳо сервер). Калидҳои AI ҳеҷ гоҳ ба браузер намераванд.
 * Агар танҳо AI_API_KEY дода шавад, провайдер аз рӯи префикси калид муайян мешавад.
 */
import 'server-only';

export interface AIConfig { apiKey: string; apiKeys: string[]; baseUrl: string; model: string; models: string[]; provider: string; extraHeaders: Record<string, string> }

/** AI_API_KEY метавонад якчанд калид бо вергул бошад: асосӣ + захиравӣ */
export const splitKeys = (v?: string) => (v ?? '').split(/[,\s]+/).map((k) => k.trim()).filter(Boolean);
export interface EmbeddingConfig { apiKey: string; apiKeys: string[]; baseUrl: string; model: string }

export function detectAIProvider(key: string): { provider: string; baseUrl: string; model: string; embedModel: string | null } {
  if (key.startsWith('sk-or-')) return { provider: 'openrouter', baseUrl: 'https://openrouter.ai/api/v1', model: 'openai/gpt-4.1-mini', embedModel: 'openai/text-embedding-3-small' };
  if (key.startsWith('sk-ant-')) return { provider: 'anthropic', baseUrl: 'https://api.anthropic.com/v1', model: 'claude-sonnet-5-5', embedModel: null };
  // Калидҳои Google AI Studio: «AIza…» (кӯҳна) ва «AQ.…» (нав)
  if (key.startsWith('AIza') || key.startsWith('AQ.')) return { provider: 'gemini', baseUrl: 'https://generativelanguage.googleapis.com/v1beta/openai', model: 'gemini-3.5-flash-lite,gemini-3.5-flash,gemini-3.6-flash,gemini-3.8-flash,gemini-3.1-flash-lite,gemini-flash-latest', embedModel: 'gemini-embedding-001' };
  if (key.startsWith('gsk_')) return { provider: 'groq', baseUrl: 'https://api.groq.com/openai/v1', model: 'llama-3.3-70b-versatile', embedModel: null };
  return { provider: 'openai', baseUrl: 'https://api.openai.com/v1', model: 'gpt-4.1-mini', embedModel: 'text-embedding-3-small' };
}

export function aiConfig(): AIConfig | null {
  const apiKeys = splitKeys(process.env.AI_API_KEY);
  const apiKey = apiKeys[0];
  if (!apiKey) return null;
  const d = detectAIProvider(apiKey);
  const baseUrl = (process.env.AI_API_BASE_URL?.trim() || d.baseUrl).replace(/\/+$/, '');
  // AI_MODEL_NAME метавонад рӯйхат бошад (бо вергул): ҳангоми 429/5xx модели навбатӣ истифода мешавад
  const models = (process.env.AI_MODEL_NAME?.trim() || d.model).split(',').map((m) => m.trim()).filter(Boolean);
  const model = models[0]!;
  const extraHeaders: Record<string, string> = {};
  if (baseUrl.includes('openrouter.ai')) { extraHeaders['HTTP-Referer'] = process.env.NEXT_PUBLIC_APP_URL || 'https://localhost'; extraHeaders['X-Title'] = 'Trade Journal'; }
  return { apiKey, apiKeys, baseUrl, model, models, provider: d.provider, extraHeaders };
}

export function embeddingConfig(): EmbeddingConfig | null {
  const apiKeys = splitKeys(process.env.EMBEDDING_API_KEY).length ? splitKeys(process.env.EMBEDDING_API_KEY) : splitKeys(process.env.AI_API_KEY);
  const apiKey = apiKeys[0];
  if (!apiKey) return null;
  const d = detectAIProvider(apiKey);
  const baseUrl = (process.env.EMBEDDING_BASE_URL?.trim() || (process.env.EMBEDDING_API_KEY ? d.baseUrl : process.env.AI_API_BASE_URL?.trim() || d.baseUrl)).replace(/\/+$/, '');
  const model = process.env.EMBEDDING_MODEL_NAME?.trim() && (process.env.EMBEDDING_API_KEY || d.provider === 'openai' || process.env.EMBEDDING_MODEL_NAME.trim().startsWith('gemini')) ? process.env.EMBEDDING_MODEL_NAME.trim() : d.embedModel;
  if (!model) return null;
  return { apiKey, apiKeys, baseUrl, model };
}

export function supabaseEnv() {
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const anon = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  const service = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !anon || !service) throw new Error('Supabase env missing');
  return { url, anon, service };
}
