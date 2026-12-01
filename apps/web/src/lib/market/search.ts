/**
 * Ҷустуҷӯи универсалӣ: каталоги маҳаллӣ + 300+ Bybit Linear + Yahoo (стокҳо, ETF,
 * индексҳо, фючерсҳо, форекс). Spot-крипто ҳеҷ гоҳ баргардонида намешавад.
 */
import 'server-only';
import { FEATURED_INSTRUMENTS, categoryOf, instrumentFromBybit, instrumentFromYahoo, type Instrument, type InstrumentCategory } from '@tj/shared';
import { adminClient } from '../supabase/server';
import { listLinearInstruments } from './bybit';
import { yahooSearch } from './yahoo';

export interface SearchItem extends Instrument { origin: 'featured' | 'catalog' | 'bybit' | 'yahoo' }

function inCategory(i: Instrument, cat?: InstrumentCategory | null) {
  if (!cat || cat === 'featured') return true;
  return categoryOf(i.asset_class) === cat;
}

export async function featuredList(cat?: InstrumentCategory | null): Promise<SearchItem[]> {
  const { data } = await adminClient().from('instrument_catalog').select('*').eq('is_featured', true).order('sort_order');
  const list = (data?.length ? data : FEATURED_INSTRUMENTS) as Instrument[];
  return list.filter((i) => inCategory(i, cat)).map((i) => ({ ...i, contract_size: Number(i.contract_size), origin: 'featured' as const }));
}

export async function searchInstruments(qRaw: string, cat?: InstrumentCategory | null): Promise<SearchItem[]> {
  const q = qRaw.trim();
  if (!q) return featuredList(cat);
  const Q = q.toUpperCase().replace(/[^A-Z0-9.^=\-_]/g, '');

  const [catalog, bybit, yahoo] = await Promise.allSettled([
    adminClient().from('instrument_catalog').select('*').or(`symbol.ilike.%${Q}%,display_name.ilike.%${q.replace(/[%,()]/g, '')}%`).limit(30),
    cat && cat !== 'crypto' && cat !== 'featured' ? Promise.resolve([]) : listLinearInstruments(),
    cat === 'crypto' ? Promise.resolve([]) : yahooSearch(q),
  ]);

  const out = new Map<string, SearchItem>();
  const push = (i: Instrument | null, origin: SearchItem['origin']) => {
    if (!i || out.has(i.symbol) || !inCategory(i, cat)) return;
    out.set(i.symbol, { ...i, contract_size: Number(i.contract_size), origin });
  };

  if (catalog.status === 'fulfilled') for (const r of (catalog.value.data ?? []) as Instrument[]) push(r, r.is_featured ? 'featured' : 'catalog');
  if (bybit.status === 'fulfilled') {
    const hits = bybit.value.filter((b) => b.symbol.includes(Q) || b.baseCoin === Q);
    hits.sort((a, b) => rank(a.symbol, Q) - rank(b.symbol, Q));
    for (const b of hits.slice(0, 25)) push(instrumentFromBybit(b), 'bybit');
  }
  if (yahoo.status === 'fulfilled') for (const y of yahoo.value) push(instrumentFromYahoo(y), 'yahoo');

  return [...out.values()].sort((a, b) => rank(a.symbol, Q) - rank(b.symbol, Q) || Number(b.is_featured) - Number(a.is_featured)).slice(0, 40);
}

function rank(sym: string, Q: string): number {
  if (sym === Q || sym === `${Q}USDT`) return 0;
  if (sym.startsWith(Q)) return 1;
  return 2;
}
