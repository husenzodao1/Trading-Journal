/**
 * Тағйирёбандаҳои муҳит (танҳо сервер). Калидҳои AI ҳеҷ гоҳ ба браузер намераванд.
 * Агар танҳо AI_API_KEY дода шавад, провайдер аз рӯи префикси калид муайян мешавад.
 */
import 'server-only';

export interface AIConfig { apiKey: string; baseUrl: string; model: string; provider: string; extraHeaders: Record<string, string> }
export interface EmbeddingConfig { apiKey: string; baseUrl: string; model: string }

export function detectAIProvider(key: string): { provider: string; baseUrl: string; model: string; embedModel: string | null } {
  if (key.startsWith('sk-or-')) return { provider: 'openrouter', baseUrl: 'https://openrouter.ai/api/v1', model: 'openai/gpt-4.1-mini', embedModel: 'openai/text-embedding-3-small' };
  if (key.startsWith('sk-ant-')) return { provider: 'anthropic', baseUrl: 'https://api.anthropic.com/v1', model: 'claude-sonnet-5-5', embedModel: null };
  if (key.startsWith('AIza')) return { provider: 'gemini', baseUrl: 'https://generativelanguage.googleapis.com/v1beta/openai', model: 'gemini-2.5-flash', embedModel: 'gemini-embedding-001' };
  if (key.startsWith('gsk_')) return { provider: 'groq', baseUrl: 'https://api.groq.com/openai/v1', model: 'llama-3.3-70b-versatile', embedModel: null };
  return { provider: 'openai', baseUrl: 'https://api.openai.com/v1', model: 'gpt-4.1-mini', embedModel: 'text-embedding-3-small' };
}

export function aiConfig(): AIConfig | null {
  const apiKey = process.env.AI_API_KEY?.trim();
  if (!apiKey) return null;
  const d = detectAIProvider(apiKey);
  const baseUrl = (process.env.AI_API_BASE_URL?.trim() || d.baseUrl).replace(/\/+$/, '');
  const model = process.env.AI_MODEL_NAME?.trim() || d.model;
  const extraHeaders: Record<string, string> = {};
  if (baseUrl.includes('openrouter.ai')) { extraHeaders['HTTP-Referer'] = process.env.NEXT_PUBLIC_APP_URL || 'https://localhost'; extraHeaders['X-Title'] = 'Trade Journal'; }
  return { apiKey, baseUrl, model, provider: d.provider, extraHeaders };
}

export function embeddingConfig(): EmbeddingConfig | null {
  const ai = process.env.AI_API_KEY?.trim();
  const apiKey = process.env.EMBEDDING_API_KEY?.trim() || ai;
  if (!apiKey) return null;
  const d = detectAIProvider(apiKey);
  const baseUrl = (process.env.EMBEDDING_BASE_URL?.trim() || (process.env.EMBEDDING_API_KEY ? d.baseUrl : process.env.AI_API_BASE_URL?.trim() || d.baseUrl)).replace(/\/+$/, '');
  const model = process.env.EMBEDDING_MODEL_NAME?.trim() && (process.env.EMBEDDING_API_KEY || d.provider === 'openai') ? process.env.EMBEDDING_MODEL_NAME.trim() : d.embedModel;
  if (!model) return null;
  return { apiKey, baseUrl, model };
}

export function supabaseEnv() {
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const anon = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  const service = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !anon || !service) throw new Error('Supabase env missing');
  return { url, anon, service };
}
