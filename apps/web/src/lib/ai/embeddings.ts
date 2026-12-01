/** Embedding-и заметкаҳо (1536). Агар провайдер embedding надошта бошад → null (ҷустуҷӯи матнӣ истифода мешавад). */
import 'server-only';
import { embeddingConfig } from '../env';

export async function embed(text: string): Promise<number[] | null> {
  const cfg = embeddingConfig();
  const input = text.trim().slice(0, 8000);
  if (!cfg || !input) return null;
  try {
    const res = await fetch(`${cfg.baseUrl}/embeddings`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${cfg.apiKey}` },
      body: JSON.stringify({ model: cfg.model, input, dimensions: 1536 }),
      signal: AbortSignal.timeout(15000),
    });
    if (!res.ok) return null;
    const j = (await res.json()) as { data?: Array<{ embedding: number[] }> };
    const v = j.data?.[0]?.embedding;
    return v && v.length === 1536 ? v : null;
  } catch {
    return null;
  }
}

export const toPgVector = (v: number[]) => `[${v.map((x) => (Number.isFinite(x) ? x.toFixed(6) : '0')).join(',')}]`;
