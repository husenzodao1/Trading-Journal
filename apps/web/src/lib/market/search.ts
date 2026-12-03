/**
 * Ҷустуҷӯи универсалӣ: каталоги маҳаллӣ + 500+ фючерсҳои OKX USDT-SWAP + Yahoo (стокҳо, ETF,
 * индексҳо, фючерсҳо, форекс). Спот-крипто аз OKX SPOT (BTC-USDT) ҳамчун асбоби алоҳида.
 */
import 'server-only';
import { FEATURED_INSTRUMENTS, categoryOf, instrumentFromOkx, instrumentFromOkxSpot, instrumentFromYahoo, type Instrument, type InstrumentCategory } from '@tj/shared';
import { serverClient } from '../supabase/server';
import { listCryptoPerps, listCryptoSpots } from './crypto';
import { yahooSearch } from './yahoo';

export interface SearchItem extends Instrument { origin: 'featured' | 'catalog' | 'okx' | 'yahoo' }

function inCategory(i: Instrument, cat?: InstrumentCategory | null) {
  if (!cat || cat === 'featured') return true;
  return categoryOf(i.asset_class) === cat;
}

export async function featuredList(cat?: InstrumentCategory | null): Promise<SearchItem[]> {
  const { data } = await serverClient().from('instrument_catalog').select('*').eq('is_featured', true).order('sort_order');
  const list = (data?.length ? data : FEATURED_INSTRUMENTS) as Instrument[];
  return list.filter((i) => inCategory(i, cat)).map((i) => ({ ...i, contract_size: Number(i.contract_size), origin: 'featured' as const }));
}

export async function searchInstruments(qRaw: string, cat?: InstrumentCategory | null): Promise<SearchItem[]> {
  const q = qRaw.trim();
  if (!q) return featuredList(cat);
  const Q = q.toUpperCase().replace(/[^A-Z0-9.^=\-_]/g, '');

  const noCrypto = !!cat && cat !== 'crypto' && cat !== 'featured';
  const [catalog, crypto, yahoo, spots] = await Promise.allSettled([
    serverClient().from('instrument_catalog').select('*').or(`symbol.ilike.%${Q}%,display_name.ilike.%${q.replace(/[%,()]/g, '')}%`).limit(30),
    cat && cat !== 'crypto' && cat !== 'featured' ? Promise.resolve([]) : listCryptoPerps(),
    cat === 'crypto' ? Promise.resolve([]) : yahooSearch(q),
    noCrypto ? Promise.resolve([]) : listCryptoSpots(),
  ]);

  const out = new Map<string, SearchItem>();
  const push = (i: Instrument | null, origin: SearchItem['origin']) => {
    if (!i || out.has(i.symbol) || !inCategory(i, cat)) return;
    out.set(i.symbol, { ...i, contract_size: Number(i.contract_size), origin });
  };

  if (catalog.status === 'fulfilled') for (const r of (catalog.value.data ?? []) as Instrument[]) push(r, r.is_featured ? 'featured' : 'catalog');
  if (crypto.status === 'fulfilled') {
    const items = crypto.value.map(instrumentFromOkx).filter((i) => i.symbol.includes(Q));
    items.sort((a, b) => rank(a.symbol, Q) - rank(b.symbol, Q));
    for (const i of items.slice(0, 25)) push(i, 'okx');
  }
  if (spots.status === 'fulfilled') {
    const base = Q.replace(/-?USDT$/, '');
    const items = spots.value.map(instrumentFromOkxSpot).filter((i) => i.symbol.replace('-', '').includes(base));
    items.sort((a, b) => rank(a.symbol.replace('-', ''), Q) - rank(b.symbol.replace('-', ''), Q));
    for (const i of items.slice(0, 12)) push(i, 'okx');
  }
  if (yahoo.status === 'fulfilled') for (const y of yahoo.value) push(instrumentFromYahoo(y), 'yahoo');

  return [...out.values()].sort((a, b) => rank(a.symbol, Q) - rank(b.symbol, Q) || Number(b.is_featured) - Number(a.is_featured)).slice(0, 40);
}

function rank(sym: string, Q: string): number {
  if (sym === Q || sym === `${Q}USDT`) return 0;
  if (sym.startsWith(Q)) return 1;
  return 2;
}
