/**
 * Каталоги асбобҳо: 60 пешфарзи интихобшуда + ҳалкунандаи динамикӣ.
 * Ҳар рамзе, ки тавассути ҷустуҷӯ ёфт шавад (OKX USDT-SWAP ё Yahoo),
 * ба ҳамин шакл табдил ёфта, дар `instrument_catalog` сабт мешавад.
 */
export type AssetClass = 'crypto_perp' | 'crypto_spot' | 'forex' | 'stock' | 'index_future' | 'commodity_future';
export type Provider = 'okx_swap' | 'okx_spot' | 'yahoo' | 'mt5';

/** BTCUSDT → BTC-USDT-SWAP (рамзи фючерси perpetual дар OKX) */
export const okxInstId = (symbol: string) => `${symbol.replace(/USDT$/, '')}-USDT-SWAP`;

export interface Instrument {
  symbol: string;
  display_name: string;
  asset_class: AssetClass;
  provider: Provider;
  upstream_symbol: string;
  contract_size: number;
  decimals: number;
  is_featured: boolean;
  sort_order: number;
}

export type InstrumentCategory = 'featured' | 'crypto' | 'forex' | 'index_metal' | 'stock';

export const CATEGORY_LABELS: Record<InstrumentCategory, string> = {
  featured: 'Асосӣ',
  crypto: 'Крипто',
  forex: 'Форекс',
  index_metal: 'Индекс ва Металл',
  stock: 'Стокҳо',
};

export function categoryOf(ac: AssetClass): Exclude<InstrumentCategory, 'featured'> {
  switch (ac) {
    case 'crypto_perp': case 'crypto_spot': return 'crypto';
    case 'forex': return 'forex';
    case 'stock': return 'stock';
    default: return 'index_metal';
  }
}

const CRYPTO: Array<[string, number]> = [
  ['BTCUSDT', 1], ['ETHUSDT', 2], ['SOLUSDT', 3], ['XRPUSDT', 4], ['BNBUSDT', 2], ['DOGEUSDT', 5],
  ['ADAUSDT', 4], ['TRXUSDT', 5], ['AVAXUSDT', 3], ['LINKUSDT', 3], ['TONUSDT', 4], ['SUIUSDT', 4],
  ['DOTUSDT', 3], ['LTCUSDT', 2], ['BCHUSDT', 2], ['NEARUSDT', 3], ['APTUSDT', 3], ['UNIUSDT', 3],
  ['ICPUSDT', 3], ['ARBUSDT', 4], ['OPUSDT', 4], ['INJUSDT', 3], ['TIAUSDT', 4], ['ATOMUSDT', 3],
  ['ETCUSDT', 3], ['FILUSDT', 3], ['RENDERUSDT', 3], ['FETUSDT', 4], ['AAVEUSDT', 2], ['WIFUSDT', 4],
];
const FOREX = ['EURUSD', 'GBPUSD', 'USDJPY', 'USDCHF', 'AUDUSD', 'USDCAD', 'NZDUSD', 'EURGBP', 'EURJPY', 'GBPJPY',
  'EURCHF', 'EURAUD', 'EURCAD', 'EURNZD', 'GBPAUD', 'GBPCAD', 'GBPCHF', 'AUDJPY', 'CADJPY', 'CHFJPY'];
const OTHER: Array<[string, string, AssetClass, string, number, number]> = [
  // Spot metals: OKX USDT perpetuals track spot 24/7 with real 1-minute data (Yahoo futures had
  // empty minutes and a futures premium vs spot)
  ['XAUUSD', 'Gold / USD', 'commodity_future', 'XAU-USDT-SWAP', 100, 2],
  ['XAGUSD', 'Silver / USD', 'commodity_future', 'XAG-USDT-SWAP', 5000, 3],
  ['XPTUSD', 'Platinum / USD', 'commodity_future', 'XPT-USDT-SWAP', 100, 2],
  ['XPDUSD', 'Palladium / USD', 'commodity_future', 'XPD-USDT-SWAP', 100, 2],
  ['USOIL', 'WTI Crude Oil', 'commodity_future', 'CL=F', 1000, 2],
  ['UKOIL', 'Brent Crude Oil', 'commodity_future', 'BZ=F', 1000, 2],
  ['NATGAS', 'Natural Gas', 'commodity_future', 'NG=F', 10000, 3],
  ['US30', 'Dow Jones 30', 'index_future', 'YM=F', 1, 0],
  ['NAS100', 'Nasdaq 100', 'index_future', 'NQ=F', 1, 2],
  ['SPX500', 'S&P 500', 'index_future', 'ES=F', 1, 2],
];

export const FEATURED_INSTRUMENTS: Instrument[] = (() => {
  const out: Instrument[] = [];
  let i = 0;
  for (const [s, d] of CRYPTO) out.push({ symbol: s, display_name: `${s.slice(0, -4)} / USDT Perp`, asset_class: 'crypto_perp', provider: 'okx_swap', upstream_symbol: okxInstId(s), contract_size: 1, decimals: d, is_featured: true, sort_order: ++i });
  for (const s of FOREX) out.push({ symbol: s, display_name: `${s.slice(0, 3)} / ${s.slice(3)}`, asset_class: 'forex', provider: 'yahoo', upstream_symbol: `${s}=X`, contract_size: 100000, decimals: s.includes('JPY') ? 3 : 5, is_featured: true, sort_order: ++i });
  for (const [s, n, ac, u, cs, d] of OTHER) out.push({ symbol: s, display_name: n, asset_class: ac, provider: u.endsWith('-SWAP') ? 'okx_swap' : 'yahoo', upstream_symbol: u, contract_size: cs, decimals: d, is_featured: true, sort_order: ++i });
  return out;
})();

export const FEATURED_BY_SYMBOL = new Map(FEATURED_INSTRUMENTS.map((x) => [x.symbol, x]));
export const FEATURED_BY_UPSTREAM = new Map(FEATURED_INSTRUMENTS.map((x) => [x.upstream_symbol, x]));

/** OKX `public/instruments?instType=SWAP` (танҳо USDT-margined linear perpetual) → Instrument */
export interface OkxSwapInfo { instId: string; settleCcy?: string; ctType?: string; state?: string; tickSz?: string; ctValCcy?: string }
export function decimalsFromTick(tick?: string): number {
  if (!tick) return 2;
  const n = Number(tick);
  if (!isFinite(n) || n <= 0) return 2;
  if (tick.includes('e-')) return Number(tick.split('e-')[1]);
  const frac = tick.split('.')[1];
  return frac ? frac.replace(/0+$/, '').length : 0;
}
export function isOkxLinearUsdt(i: OkxSwapInfo): boolean {
  return /^[A-Z0-9]+-USDT-SWAP$/.test(i.instId) && (i.settleCcy ?? 'USDT') === 'USDT' && (i.ctType ?? 'linear') === 'linear' && (i.state ?? 'live') === 'live';
}
export function instrumentFromOkx(info: OkxSwapInfo): Instrument {
  const base = info.instId.split('-')[0]!;
  const symbol = `${base}USDT`;
  const f = FEATURED_BY_SYMBOL.get(symbol);
  if (f) return f;
  return {
    symbol, display_name: `${base} / USDT Perp`, asset_class: 'crypto_perp', provider: 'okx_swap', upstream_symbol: info.instId,
    contract_size: 1, decimals: decimalsFromTick(info.tickSz), is_featured: false, sort_order: 1000,
  };
}

/** Спот (true) ё фючерс/дериватив (false) */
export const isSpotClass = (ac: string) => ac === 'crypto_spot' || ac === 'forex' || ac === 'stock';
export interface OkxSpotInfo { instId: string; quoteCcy?: string; state?: string; tickSz?: string; instType?: string }
export function isOkxSpotUsdt(i: OkxSpotInfo): boolean {
  return /^[A-Z0-9]+-USDT$/.test(i.instId) && (i.state ?? 'live') === 'live';
}
/** OKX spot BTC-USDT → Instrument (symbol BTC-USDT, distinct from the BTCUSDT perpetual) */
export function instrumentFromOkxSpot(info: OkxSpotInfo): Instrument {
  const base = info.instId.split('-')[0]!;
  return {
    symbol: info.instId, display_name: `${base} / USDT Spot`, asset_class: 'crypto_spot', provider: 'okx_spot', upstream_symbol: info.instId,
    contract_size: 1, decimals: decimalsFromTick(info.tickSz), is_featured: false, sort_order: 1100,
  };
}

/** Yahoo Finance search quote → Instrument (spot crypto рад мешавад) */
export interface YahooQuote { symbol: string; quoteType?: string; shortname?: string; longname?: string; exchange?: string }
const INDEX_FUTURE_ROOTS = new Set(['ES', 'NQ', 'YM', 'RTY', 'MES', 'MNQ', 'MYM', 'M2K', 'NKD', 'FDAX', 'VX']);
export function instrumentFromYahoo(q: YahooQuote): Instrument | null {
  const f = FEATURED_BY_UPSTREAM.get(q.symbol);
  if (f) return f;
  const type = (q.quoteType || '').toUpperCase();
  const name = (q.shortname || q.longname || q.symbol).trim();
  if (type === 'EQUITY' || type === 'ETF') {
    return { symbol: q.symbol.toUpperCase(), display_name: name, asset_class: 'stock', provider: 'yahoo', upstream_symbol: q.symbol, contract_size: 1, decimals: 2, is_featured: false, sort_order: 1000 };
  }
  if (type === 'CURRENCY') {
    const s = q.symbol.replace('=X', '').toUpperCase();
    if (!/^[A-Z]{6}$/.test(s)) return null;
    return { symbol: s, display_name: `${s.slice(0, 3)} / ${s.slice(3)}`, asset_class: 'forex', provider: 'yahoo', upstream_symbol: q.symbol, contract_size: 100000, decimals: s.includes('JPY') ? 3 : 5, is_featured: false, sort_order: 1000 };
  }
  if (type === 'FUTURE') {
    const root = q.symbol.replace(/=F$/, '').replace(/[A-Z]\d{2}\..*$/, '');
    const ac: AssetClass = INDEX_FUTURE_ROOTS.has(root) ? 'index_future' : 'commodity_future';
    return { symbol: q.symbol.toUpperCase(), display_name: name, asset_class: ac, provider: 'yahoo', upstream_symbol: q.symbol, contract_size: 1, decimals: 2, is_featured: false, sort_order: 1000 };
  }
  if (type === 'INDEX') {
    return { symbol: q.symbol.toUpperCase(), display_name: name, asset_class: 'index_future', provider: 'yahoo', upstream_symbol: q.symbol, contract_size: 1, decimals: 2, is_featured: false, sort_order: 1000 };
  }
  return null; // CRYPTOCURRENCY (spot), MUTUALFUND ва ғайра — рад
}
