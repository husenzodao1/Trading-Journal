/**
 * Математикаи универсалии савдо (крипто, форекс, стокҳо, индексҳо, металлҳо, нафт).
 * Ҳамаи формулаҳо аз SRS §3; натиҷаҳо бо USD.
 */
import type { AssetClass } from './instruments';

export type Direction = 'BUY' | 'SELL';
export type Session = 'Asia' | 'London' | 'NewYork';

export interface TradeMathInput {
  symbol: string;
  asset_class: AssetClass;
  contract_size: number;
  direction: Direction;
  entry: number;
  exit?: number | null;
  sl?: number | null;
  lot: number;
  leverage: number;
  commission?: number;
  swap?: number;
  /** Қурби асъори квота → USD барои ҷуфтҳои кросс (масалан GBP→USD барои EURGBP). Ихтиёрӣ. */
  quoteUsdRate?: number;
}

export const round = (v: number, d = 2): number => {
  const p = 10 ** d;
  return Math.round((v + Number.EPSILON) * p) / p;
};

export const dirSign = (d: Direction): 1 | -1 => (d === 'BUY' ? 1 : -1);

function fxParts(symbol: string): { base: string; quote: string } | null {
  const s = symbol.replace('=X', '').toUpperCase();
  if (!/^[A-Z]{6}$/.test(s)) return null;
  return { base: s.slice(0, 3), quote: s.slice(3) };
}

/** Маржа = (нарх × лот × андозаи контракт) / плечо; барои FX бо асоси USD: (лот × 100000) / плечо */
export function computeMargin(i: TradeMathInput): number {
  if (!(i.leverage > 0) || !(i.lot > 0)) return 0;
  if (i.asset_class === 'forex') {
    const p = fxParts(i.symbol);
    if (p?.base === 'USD') return round((i.lot * i.contract_size) / i.leverage);
    const notionalQuote = i.entry * i.lot * i.contract_size;
    if (p && p.quote !== 'USD' && i.quoteUsdRate) return round((notionalQuote * i.quoteUsdRate) / i.leverage);
    return round(notionalQuote / i.leverage);
  }
  return round((i.entry * i.lot * i.contract_size) / i.leverage);
}

/** PnL-и умумӣ бо USD */
export function computeGrossPnl(i: TradeMathInput): number {
  if (i.exit == null || !isFinite(i.exit)) return 0;
  const raw = dirSign(i.direction) * (i.exit - i.entry) * i.lot * i.contract_size;
  if (i.asset_class === 'forex') {
    const p = fxParts(i.symbol);
    if (p && p.quote !== 'USD') {
      if (i.quoteUsdRate && i.quoteUsdRate > 0) return round(raw * i.quoteUsdRate);
      if (p.base === 'USD' || ['JPY', 'CHF', 'CAD'].includes(p.quote)) return round(raw / i.exit);
    }
  }
  return round(raw);
}

export function computeNetPnl(i: TradeMathInput): number {
  return round(computeGrossPnl(i) + (i.swap ?? 0) - (i.commission ?? 0));
}

export function computeRR(i: Pick<TradeMathInput, 'direction' | 'entry' | 'exit' | 'sl'>): number {
  if (i.sl == null || i.exit == null) return 0;
  const risk = Math.abs(i.entry - i.sl);
  if (!(risk > 0)) return 0;
  return round((dirSign(i.direction) * (i.exit - i.entry)) / risk, 2);
}

/** Сессия аз рӯи соати UTC-и `opened_at` */
export function classifySession(openedAt: Date | string | number): Session {
  const h = new Date(openedAt).getUTCHours();
  if (h >= 8 && h <= 12) return 'London';
  if (h >= 13 && h <= 21) return 'NewYork';
  return 'Asia';
}

export const SESSION_LABELS: Record<Session, string> = { Asia: 'Осиё', London: 'Лондон', NewYork: 'Ню-Йорк' };

export function disciplineScore(checked: string[], all: string[]): number {
  const total = new Set([...all, ...checked]).size;
  if (!total) return 0;
  return Math.round((new Set(checked).size / total) * 100);
}

export interface ComputedTrade { margin: number; pnl: number; rr: number; session: Session }
export function computeTrade(i: TradeMathInput, openedAt: Date | string): ComputedTrade {
  return { margin: computeMargin(i), pnl: computeNetPnl(i), rr: computeRR(i), session: classifySession(openedAt) };
}

/** Баланси ҷорӣ = баланси дастӣ + ҷамъи PnL-и ҳамаи савдоҳои басташуда */
export function currentBalance(manualBalance: number, closedPnls: number[]): number {
  return round(manualBalance + closedPnls.reduce((a, b) => a + b, 0));
}

// ---------------- Омор ----------------
export interface StatTrade { pnl: number; rr: number; opened_at: string; session?: Session | string; mood?: string | null; tags?: string[]; discipline_score?: number }
export interface PortfolioStats {
  count: number; wins: number; losses: number; winRate: number; netPnl: number;
  grossProfit: number; grossLoss: number; profitFactor: number; avgRR: number;
  maxDrawdown: number; maxDrawdownPct: number; bestTrade: number; worstTrade: number;
}
export function portfolioStats(trades: StatTrade[], startBalance: number): PortfolioStats {
  const chrono = [...trades].sort((a, b) => a.opened_at.localeCompare(b.opened_at));
  const wins = chrono.filter((t) => t.pnl > 0);
  const losses = chrono.filter((t) => t.pnl < 0);
  const grossProfit = wins.reduce((s, t) => s + t.pnl, 0);
  const grossLoss = Math.abs(losses.reduce((s, t) => s + t.pnl, 0));
  let eq = startBalance, peak = startBalance, maxDD = 0, maxDDPct = 0;
  for (const t of chrono) {
    eq += t.pnl;
    if (eq > peak) peak = eq;
    const dd = peak - eq;
    if (dd > maxDD) { maxDD = dd; maxDDPct = peak > 0 ? (dd / peak) * 100 : 0; }
  }
  return {
    count: chrono.length, wins: wins.length, losses: losses.length,
    winRate: chrono.length ? round((wins.length / chrono.length) * 100, 1) : 0,
    netPnl: round(chrono.reduce((s, t) => s + t.pnl, 0)),
    grossProfit: round(grossProfit), grossLoss: round(grossLoss),
    profitFactor: grossLoss > 0 ? round(grossProfit / grossLoss) : grossProfit > 0 ? 99 : 0,
    avgRR: chrono.length ? round(chrono.reduce((s, t) => s + t.rr, 0) / chrono.length) : 0,
    maxDrawdown: round(maxDD), maxDrawdownPct: round(maxDDPct, 1),
    bestTrade: chrono.length ? Math.max(...chrono.map((t) => t.pnl)) : 0,
    worstTrade: chrono.length ? Math.min(...chrono.map((t) => t.pnl)) : 0,
  };
}

export function groupBreakdown<T extends StatTrade>(trades: T[], key: (t: T) => string | string[] | null | undefined) {
  const map = new Map<string, { label: string; count: number; wins: number; pnl: number }>();
  for (const t of trades) {
    const k = key(t);
    const keys = Array.isArray(k) ? k : k ? [k] : [];
    for (const label of keys) {
      const g = map.get(label) ?? { label, count: 0, wins: 0, pnl: 0 };
      g.count++; if (t.pnl > 0) g.wins++; g.pnl = round(g.pnl + t.pnl);
      map.set(label, g);
    }
  }
  return [...map.values()].map((g) => ({ ...g, winRate: g.count ? round((g.wins / g.count) * 100, 1) : 0 })).sort((a, b) => b.pnl - a.pnl);
}
