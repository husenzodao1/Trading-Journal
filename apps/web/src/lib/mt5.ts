/** Мувофиқкунии рамзҳои брокер (XAUUSD.m, GOLD, US500 …) ба каталог */
import type { AssetClass } from '@tj/shared';

const FX = new Set(['USD', 'EUR', 'GBP', 'JPY', 'CHF', 'AUD', 'CAD', 'NZD', 'SEK', 'NOK', 'SGD', 'HKD', 'ZAR', 'MXN', 'TRY', 'PLN']);
const ALIASES: Record<string, string> = { GOLD: 'XAUUSD', SILVER: 'XAGUSD', WTI: 'USOIL', BRENT: 'UKOIL', DJ30: 'US30', USTEC: 'NAS100', NDX100: 'NAS100', US500: 'SPX500', SPX: 'SPX500', XNGUSD: 'NATGAS' };

export function normalizeBrokerSymbol(raw: string): string {
  const s = raw.toUpperCase().replace(/[.\-_#!].*$/, '').replace(/(PRO|ECN|RAW|MICRO)$/, '');
  const s2 = /^[A-Z]{6}M$/.test(s) ? s.slice(0, 6) : s;
  return ALIASES[s2] ?? s2;
}

export function guessClass(sym: string): AssetClass {
  if (/^[A-Z]{6}$/.test(sym) && FX.has(sym.slice(0, 3)) && FX.has(sym.slice(3))) return 'forex';
  if (/USDT$/.test(sym)) return 'crypto_perp';
  if (/^X(AU|AG|PT|PD)|OIL|GAS/.test(sym)) return 'commodity_future';
  if (/\d/.test(sym)) return 'index_future';
  return 'stock';
}

