/**
 * Интиқоли архив ба телефон ҳангоми пуршавии база.
 * checksum = SHA-256 аз JSON-и каноникии сатри савдо — сервер ҳангоми тасдиқ
 * онро аз нав ҳисоб мекунад, то боварӣ ҳосил шавад, ки телефон ҳамон версияро нигоҳ доштааст.
 */
import 'server-only';
import { createHash } from 'node:crypto';

function canonical(v: unknown): string {
  if (Array.isArray(v)) return `[${v.map(canonical).join(',')}]`;
  if (v && typeof v === 'object') return `{${Object.keys(v as object).sort().map((k) => `${JSON.stringify(k)}:${canonical((v as Record<string, unknown>)[k])}`).join(',')}}`;
  return JSON.stringify(v ?? null);
}
export const tradeChecksum = (t: Record<string, unknown>) => createHash('sha256').update(canonical(t)).digest('hex');
