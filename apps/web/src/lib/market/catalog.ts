/** Каталоги асбобҳо: хондан аз Supabase, бо захираи 60 пешфарз дар код */
import 'server-only';
import { FEATURED_BY_SYMBOL, type Instrument } from '@tj/shared';
import { adminClient } from '../supabase/server';

const memo = new Map<string, { at: number; inst: Instrument }>();

export async function getInstrument(symbol: string): Promise<Instrument | null> {
  const key = symbol.toUpperCase();
  const m = memo.get(key);
  if (m && Date.now() - m.at < 10 * 60_000) return m.inst;
  const { data } = await adminClient().from('instrument_catalog').select('*').eq('symbol', key).maybeSingle();
  const inst = (data ? { ...data, contract_size: Number(data.contract_size) } : FEATURED_BY_SYMBOL.get(key)) as Instrument | undefined;
  if (inst) memo.set(key, { at: Date.now(), inst });
  return inst ?? null;
}

export async function ensureInstrument(inst: Instrument): Promise<void> {
  await adminClient().from('instrument_catalog').upsert(
    { ...inst, symbol: inst.symbol.toUpperCase(), is_featured: inst.is_featured ?? false, updated_at: new Date().toISOString() },
    { onConflict: 'symbol', ignoreDuplicates: true },
  );
  memo.delete(inst.symbol.toUpperCase());
}
