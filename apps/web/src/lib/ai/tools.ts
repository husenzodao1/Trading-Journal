/**
 * 7 абзори серверии AI (sandboxed): userId тазриқ мешавад, ҳамаи дархостҳо бо RLS.
 * Ҳар абзор { result (барои LLM), blocks (Generative UI) } бармегардонад.
 * Қоидаи ҳатмӣ: ҳар ҷавобе, ки савдоҳоро нишон медиҳад, inline_chart-и BUY/SELL дорад.
 */
import 'server-only';
import type { SupabaseClient } from '@supabase/supabase-js';
import {
  portfolioStats, groupBreakdown, round, fmtMoney, fmtTime, zonedParts, SESSION_LABELS, isTimeframe,
  type UIBlock, type Timeframe, type Session, type Candle, TradeCreateSchema,
} from '@tj/shared';
import { candlesAroundTrade, getCandles } from '../market/candles';
import { buildTradeRow, livePrice } from '../trades';
import { chartPng, structure, type Level } from './chartImage';
import { getInstrument } from '../market/catalog';
import { findSimilar } from '../similarity';
import { embed, toPgVector } from './embeddings';
import type { ToolDef } from './provider';

export interface ToolCtx { sb: SupabaseClient; userId: string; tz: string; manualBalance: number; dailyLossPct: number }
export interface ToolOut { result: unknown; blocks: UIBlock[]; images?: Array<{ label: string; url: string }> }

interface TradeRow {
  id: string; pair: string; direction: 'BUY' | 'SELL'; timeframe: string; entry_price: number; exit_price: number | null; sl: number | null; tp: number | null;
  lot: number; leverage: number; pnl: number; rr: number; status: string; opened_at: string; closed_at: string | null; session: Session;
  note: string; mood: string | null; tags: string[]; discipline_score: number; discipline_rules: Array<{ label: string; checked: boolean }>; source: string;
}
const COLS = 'id,pair,direction,timeframe,entry_price,exit_price,sl,tp,lot,leverage,pnl,rr,status,opened_at,closed_at,session,note,mood,tags,discipline_score,discipline_rules,source';
const norm = (t: Record<string, unknown>): TradeRow => ({
  ...(t as unknown as TradeRow),
  entry_price: Number(t.entry_price), exit_price: t.exit_price == null ? null : Number(t.exit_price),
  sl: t.sl == null ? null : Number(t.sl), tp: t.tp == null ? null : Number(t.tp), lot: Number(t.lot), pnl: Number(t.pnl), rr: Number(t.rr),
});
const brief = (t: TradeRow, tz: string) => ({
  id: t.id, pair: t.pair, direction: t.direction, date: zonedParts(t.opened_at, tz).iso, time: fmtTime(t.opened_at, tz),
  entry: t.entry_price, exit: t.exit_price, sl: t.sl, tp: t.tp, lot: t.lot, pnl: t.pnl, rr: t.rr, session: t.session,
  mood: t.mood, tags: t.tags, discipline: t.discipline_score, note: (t.note || '').slice(0, 220), status: t.status,
});

export async function chartBlock(t: TradeRow, userId: string): Promise<UIBlock | null> {
  try {
    const tf: Timeframe = isTimeframe(t.timeframe) ? t.timeframe : 'M15';
    const r = await candlesAroundTrade(t, tf, userId, 36, 14);
    if (!r.candles.length) return null;
    return {
      type: 'inline_chart', symbol: t.pair, timeframe: r.timeframe, decimals: r.decimals, candles: r.candles.slice(-90),
      trade: {
        id: t.id, direction: t.direction, entry: t.entry_price, exit: t.exit_price, sl: t.sl, tp: t.tp, pnl: t.pnl,
        opened_at: Math.floor(Date.parse(t.opened_at) / 1000), closed_at: t.closed_at ? Math.floor(Date.parse(t.closed_at) / 1000) : null,
      },
    };
  } catch { return null; }
}
async function charts(list: TradeRow[], userId: string, max = 3) {
  const out = await Promise.all(list.slice(0, max).map((t) => chartBlock(t, userId)));
  return out.filter((b): b is UIBlock => !!b);
}

const sinceIso = (days?: number) => (days ? new Date(Date.now() - days * 86400_000).toISOString() : null);

async function loadTrades(ctx: ToolCtx, f: { pair?: string; asset_class?: string; days?: number; limit?: number }) {
  let q = ctx.sb.from('trades').select(COLS).order('opened_at', { ascending: false }).limit(f.limit ?? 1000);
  if (f.pair) q = q.eq('pair', f.pair.toUpperCase());
  const s = sinceIso(f.days);
  if (s) q = q.gte('opened_at', s);
  const { data, error } = await q;
  if (error) throw error;
  let rows = (data ?? []).map(norm);
  if (f.asset_class) {
    const classes = await Promise.all([...new Set(rows.map((r) => r.pair))].map(async (p) => [p, (await getInstrument(p))?.asset_class] as const));
    const m = new Map(classes);
    rows = rows.filter((r) => m.get(r.pair) === f.asset_class);
  }
  return rows;
}

// ---------------------------------------------------------------------------
export const TOOL_DEFS: ToolDef[] = [
  { type: 'function', function: { name: 'get_portfolio_stats', description: 'Омори умумӣ: PnL, Win Rate, Profit Factor, просадка, сессияҳо, ҳолатҳо ва тегҳо.', parameters: { type: 'object', properties: { pair: { type: 'string' }, asset_class: { type: 'string', enum: ['crypto_perp', 'crypto_spot', 'forex', 'stock', 'index_future', 'commodity_future'] }, timeframe_days: { type: 'integer', minimum: 1, maximum: 3650 } } } } },
  { type: 'function', function: { name: 'query_trades_and_notes', description: 'Ҷустуҷӯи савдоҳо ва заметкаҳо (SQL + маъноӣ). Чартҳои BUY/SELL худкор илова мешаванд.', parameters: { type: 'object', properties: { query: { type: 'string' }, pair: { type: 'string' }, asset_class: { type: 'string' }, mood: { type: 'string' }, tag: { type: 'string' }, session: { type: 'string', enum: ['Asia', 'London', 'NewYork'] }, direction: { type: 'string', enum: ['BUY', 'SELL'] }, outcome: { type: 'string', enum: ['win', 'loss'] }, date_from: { type: 'string', description: 'YYYY-MM-DD' }, date_to: { type: 'string', description: 'YYYY-MM-DD' }, limit: { type: 'integer', minimum: 1, maximum: 50 } } } } },
  { type: 'function', function: { name: 'get_trade_with_chart', description: 'Як савдо бо чарти пурраи нуқтаи даромад/баромад.', parameters: { type: 'object', properties: { trade_id: { type: 'string' } }, required: ['trade_id'] } } },
  { type: 'function', function: { name: 'detect_behavioral_mistakes', description: 'Аудити рафтор: revenge trading, вайрон кардани қоидаҳо ($), эмотсияҳо, overtrading, савдоҳои бе заметка.', parameters: { type: 'object', properties: { pair: { type: 'string' }, days: { type: 'integer', minimum: 1, maximum: 3650 } } } } },
  { type: 'function', function: { name: 'assess_psychological_and_trade_risk', description: 'Арзёбии хатари савдои нақшавӣ (risk_card).', parameters: { type: 'object', properties: { pair: { type: 'string' }, planned_direction: { type: 'string', enum: ['BUY', 'SELL'] }, current_mood: { type: 'string' }, planned_tags: { type: 'array', items: { type: 'string' } }, current_session: { type: 'string', enum: ['Asia', 'London', 'NewYork'] } }, required: ['pair'] } } },
  { type: 'function', function: { name: 'find_similar_chart_setups', description: 'Сетапҳои монанд аз рӯи шакли шамъҳо (pgvector + DTW).', parameters: { type: 'object', properties: { pair: { type: 'string' }, trade_id: { type: 'string' }, timeframe: { type: 'string', enum: ['M1', 'M5', 'M15', 'M30', 'H1', 'H4', 'D1'] } }, required: ['pair'] } } },
  { type: 'function', function: { name: 'get_day_breakdown', description: 'Тафсилоти як рӯз: ҳамаи савдоҳо бо чартҳо.', parameters: { type: 'object', properties: { date_iso: { type: 'string', description: 'YYYY-MM-DD' }, pair: { type: 'string' } }, required: ['date_iso'] } } },
  { type: 'function', function: { name: 'analyze_market_chart', description: 'LOOK at the live market: renders real candlestick chart images (several timeframes) that you will SEE, plus exact structure numbers (trend, swings, ATR, EMA20/50, range) and the user\'s open positions/limit orders on this pair. Use for any market analysis, entry ideas, or checking a setup.', parameters: { type: 'object', properties: { pair: { type: 'string' }, timeframes: { type: 'array', items: { type: 'string', enum: ['M1', 'M5', 'M15', 'M30', 'H1', 'H4', 'D1'] }, description: 'Default H4,H1,M15,M5' } }, required: ['pair'] } } },
  { type: 'function', function: { name: 'strategy_edge', description: 'Deep evaluation of the user\'s own strategy from history: win rate, expectancy and R for the given conditions (pair, direction, session, tags, mood) separately and combined, best/worst moods and tags, discipline impact. Use to estimate the probability that the user\'s strategy works for a setup.', parameters: { type: 'object', properties: { pair: { type: 'string' }, direction: { type: 'string', enum: ['BUY', 'SELL'] }, session: { type: 'string', enum: ['Asia', 'London', 'NewYork'] }, tags: { type: 'array', items: { type: 'string' } }, mood: { type: 'string' }, days: { type: 'integer', minimum: 1, maximum: 3650 } } } } },
  { type: 'function', function: { name: 'place_trade', description: 'Record a trade/setup for the user WITHOUT asking again when the user states it (e.g. "I bought gold at 3650, SL 3640, TP 3680" or "put a limit buy at ..."). order_type market = opened now (entry_price omitted → current price; given → that price); limit = pending order filled automatically when price reaches entry_price. SL/TP are executed automatically by the server.', parameters: { type: 'object', properties: { pair: { type: 'string' }, direction: { type: 'string', enum: ['BUY', 'SELL'] }, order_type: { type: 'string', enum: ['market', 'limit'] }, entry_price: { type: 'number' }, sl: { type: 'number' }, tp: { type: 'number' }, lot: { type: 'number' }, leverage: { type: 'integer' }, timeframe: { type: 'string', enum: ['M1', 'M5', 'M15', 'M30', 'H1', 'H4', 'D1'] }, note: { type: 'string' }, tags: { type: 'array', items: { type: 'string' } }, mood: { type: 'string' } }, required: ['pair', 'direction'] } } },
  { type: 'function', function: { name: 'close_trade', description: 'Close an open trade at the current market price, or cancel a pending limit order, when the user asks.', parameters: { type: 'object', properties: { trade_id: { type: 'string' } }, required: ['trade_id'] } } },
];

export const TOOL_LABELS: Record<string, string> = {
  analyze_market_chart: 'Смотрю график…', strategy_edge: 'Оцениваю стратегию…', place_trade: 'Записываю сделку…', close_trade: 'Закрываю сделку…',
  get_portfolio_stats: 'Считаю статистику…', query_trades_and_notes: 'Ищу сделки…', get_trade_with_chart: 'Загружаю график…',
  detect_behavioral_mistakes: 'Анализ ошибок…', assess_psychological_and_trade_risk: 'Оценка риска…', find_similar_chart_setups: 'Поиск похожих…', get_day_breakdown: 'Разбор дня…',
};
export const TOOL_LABELS_EN: Record<string, string> = {
  analyze_market_chart: 'Looking at the chart…', strategy_edge: 'Evaluating strategy…', place_trade: 'Recording trade…', close_trade: 'Closing trade…',
  get_portfolio_stats: 'Computing stats…', query_trades_and_notes: 'Searching trades…', get_trade_with_chart: 'Loading chart…',
  detect_behavioral_mistakes: 'Analyzing mistakes…', assess_psychological_and_trade_risk: 'Assessing risk…', find_similar_chart_setups: 'Finding similar…', get_day_breakdown: 'Day breakdown…',
};
export const TRADE_TOOLS = new Set(['place_trade', 'close_trade', 'query_trades_and_notes', 'get_trade_with_chart', 'detect_behavioral_mistakes', 'get_day_breakdown']);

// ---------------------------------------------------------------------------
type Args = Record<string, unknown>;
const str = (a: Args, k: string) => (typeof a[k] === 'string' && (a[k] as string).trim() ? (a[k] as string).trim() : undefined);
const int = (a: Args, k: string) => (typeof a[k] === 'number' ? Math.floor(a[k] as number) : typeof a[k] === 'string' && /^\d+$/.test(a[k] as string) ? Number(a[k]) : undefined);

export async function runTool(name: string, args: Args, ctx: ToolCtx): Promise<ToolOut> {
  switch (name) {
    case 'get_portfolio_stats': return portfolio(args, ctx);
    case 'query_trades_and_notes': return queryTrades(args, ctx);
    case 'get_trade_with_chart': return tradeWithChart(args, ctx);
    case 'detect_behavioral_mistakes': return mistakes(args, ctx);
    case 'assess_psychological_and_trade_risk': return risk(args, ctx);
    case 'find_similar_chart_setups': return similar(args, ctx);
    case 'get_day_breakdown': return day(args, ctx);
    case 'analyze_market_chart': return marketChart(args, ctx);
    case 'strategy_edge': return strategyEdge(args, ctx);
    case 'place_trade': return placeTrade(args, ctx);
    case 'close_trade': return closeTrade(args, ctx);
    default: return { result: { error: 'unknown tool' }, blocks: [] };
  }
}

async function portfolio(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const rows = (await loadTrades(ctx, { pair: str(a, 'pair'), asset_class: str(a, 'asset_class'), days: int(a, 'timeframe_days') })).filter((t) => t.status === 'CLOSED');
  // Савдоҳое, ки ба телефон интиқол ёфтаанд, ҳам ба омор дохил мешаванд
  let oq = ctx.sb.from('offloaded_trades').select('pnl,rr,opened_at,session,mood,tags,discipline_score,pair');
  if (str(a, 'pair')) oq = oq.eq('pair', str(a, 'pair')!.toUpperCase());
  const s = sinceIso(int(a, 'timeframe_days'));
  if (s) oq = oq.gte('opened_at', s);
  const { data: off } = await oq;
  const all = [...rows, ...((off ?? []).map((o) => ({ ...o, pnl: Number(o.pnl), rr: Number(o.rr) })) as unknown as TradeRow[])];
  const st = portfolioStats(all, ctx.manualBalance);
  const sessions = groupBreakdown(all, (t) => SESSION_LABELS[t.session as Session] ?? t.session);
  const moods = groupBreakdown(all, (t) => t.mood);
  const tags = groupBreakdown(all, (t) => t.tags).slice(0, 8);
  const disc = { full: all.filter((t) => t.discipline_score >= 100), broken: all.filter((t) => t.discipline_score < 100) };
  const result = {
    stats: st, sessions, moods, tags,
    discipline: { full_pnl: round(disc.full.reduce((x, t) => x + t.pnl, 0)), full_count: disc.full.length, broken_pnl: round(disc.broken.reduce((x, t) => x + t.pnl, 0)), broken_count: disc.broken.length },
    balance: round(ctx.manualBalance + all.reduce((x, t) => x + t.pnl, 0)),
  };
  const blocks: UIBlock[] = [{
    type: 'stats_grid', title: str(a, 'pair') ?? 'Ҳама асбобҳо', items: [
      { label: 'Фоидаи соф', value: fmtMoney(st.netPnl, true), tone: st.netPnl >= 0 ? 'pos' : 'neg' },
      { label: 'Win Rate', value: `${st.winRate}%`, tone: st.winRate >= 50 ? 'pos' : 'neg' },
      { label: 'Profit Factor', value: st.profitFactor.toFixed(2), tone: st.profitFactor >= 1 ? 'pos' : 'neg' },
      { label: 'Макс. просадка', value: fmtMoney(-st.maxDrawdown), tone: 'neg' },
      { label: 'Савдоҳо', value: String(st.count), tone: 'neutral' },
      { label: 'Миёнаи R:R', value: `${st.avgRR.toFixed(2)}R`, tone: st.avgRR >= 0 ? 'pos' : 'neg' },
    ],
  }];
  return { result, blocks };
}

async function queryTrades(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const limit = Math.min(int(a, 'limit') ?? 10, 50);
  let q = ctx.sb.from('trades').select(COLS).order('opened_at', { ascending: false }).limit(limit * 3);
  const pair = str(a, 'pair');
  if (pair) q = q.eq('pair', pair.toUpperCase());
  if (str(a, 'mood')) q = q.ilike('mood', str(a, 'mood')!);
  if (str(a, 'tag')) { const t = str(a, 'tag')!; q = q.contains('tags', [t.startsWith('#') ? t : `#${t}`]); }
  if (str(a, 'session')) q = q.eq('session', str(a, 'session')!);
  if (str(a, 'direction')) q = q.eq('direction', str(a, 'direction')!);
  if (str(a, 'outcome') === 'win') q = q.gt('pnl', 0);
  if (str(a, 'outcome') === 'loss') q = q.lt('pnl', 0);
  if (str(a, 'date_from')) q = q.gte('opened_at', `${str(a, 'date_from')}T00:00:00Z`);
  if (str(a, 'date_to')) q = q.lte('opened_at', `${str(a, 'date_to')}T23:59:59Z`);
  const text = str(a, 'query');

  let rows: TradeRow[] = [];
  if (text) {
    const v = await embed(text);
    if (v) {
      const { data } = await ctx.sb.rpc('search_trade_notes_semantic', { p_embedding: toPgVector(v), p_pair: pair?.toUpperCase() ?? null, p_limit: limit * 2 });
      const ids = ((data ?? []) as Array<{ id: string; similarity: number }>).filter((r) => r.similarity > 0.2).map((r) => r.id);
      if (ids.length) { const { data: d2 } = await q.in('id', ids); rows = (d2 ?? []).map(norm); }
    }
    if (!rows.length) {
      const safe = text.replace(/[%,()]/g, ' ');
      const { data: d3 } = await q.or(`note.ilike.%${safe}%,mood.ilike.%${safe}%`);
      rows = (d3 ?? []).map(norm);
    }
  } else {
    const { data, error } = await q;
    if (error) throw error;
    rows = (data ?? []).map(norm);
  }
  if (str(a, 'asset_class')) {
    const keep: TradeRow[] = [];
    for (const r of rows) if ((await getInstrument(r.pair))?.asset_class === str(a, 'asset_class')) keep.push(r);
    rows = keep;
  }
  rows = rows.slice(0, limit);
  return { result: { count: rows.length, trades: rows.map((t) => brief(t, ctx.tz)) }, blocks: await charts(rows, ctx.userId, 3) };
}

async function tradeWithChart(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const id = str(a, 'trade_id');
  if (!id || !/^[0-9a-f-]{36}$/i.test(id)) return { result: { error: 'trade_id нодуруст' }, blocks: [] };
  const { data } = await ctx.sb.from('trades').select(COLS).eq('id', id).maybeSingle();
  if (!data) return { result: { error: 'Савдо ёфт нашуд' }, blocks: [] };
  const t = norm(data);
  const b = await chartBlock(t, ctx.userId);
  return { result: { trade: { ...brief(t, ctx.tz), note: t.note, discipline_rules: t.discipline_rules } }, blocks: b ? [b] : [] };
}

async function mistakes(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const days = int(a, 'days') ?? 90;
  const rows = (await loadTrades(ctx, { pair: str(a, 'pair'), days })).filter((t) => t.status === 'CLOSED');
  const chrono = [...rows].sort((x, y) => x.opened_at.localeCompare(y.opened_at));

  // 1) Revenge trading: савдо ≤ 30 дақ пас аз зарар бо лоти ≥ ё зарари такрорӣ
  const revenge: TradeRow[] = [];
  for (let i = 1; i < chrono.length; i++) {
    const p = chrono[i - 1]!, c = chrono[i]!;
    const gapMin = (Date.parse(c.opened_at) - Date.parse(p.closed_at ?? p.opened_at)) / 60000;
    if (p.pnl < 0 && gapMin >= 0 && gapMin <= 30 && c.lot >= p.lot) revenge.push(c);
  }
  // 2) Вайрон кардани қоидаҳо
  const broken = rows.filter((t) => t.discipline_score < 100);
  const brokenCost = round(broken.filter((t) => t.pnl < 0).reduce((s, t) => s + t.pnl, 0));
  const ruleMiss = new Map<string, { count: number; pnl: number }>();
  for (const t of broken) for (const r of t.discipline_rules ?? []) if (!r.checked) {
    const g = ruleMiss.get(r.label) ?? { count: 0, pnl: 0 }; g.count++; g.pnl = round(g.pnl + t.pnl); ruleMiss.set(r.label, g);
  }
  // 3) Эмотсияҳо
  const moods = groupBreakdown(rows, (t) => t.mood).filter((m) => m.pnl < 0);
  // 4) Overtrading: рӯзҳо бо > 4 савдо
  const perDay = new Map<string, TradeRow[]>();
  for (const t of rows) { const d = zonedParts(t.opened_at, ctx.tz).iso; perDay.set(d, [...(perDay.get(d) ?? []), t]); }
  const overDays = [...perDay.entries()].filter(([, l]) => l.length > 4).map(([d, l]) => ({ date: d, count: l.length, pnl: round(l.reduce((s, t) => s + t.pnl, 0)) }));
  // 5) Сабтҳои нопурра ва телеметрия
  const unlogged = rows.filter((t) => !t.note?.trim() || !t.mood);
  const { data: logs } = await ctx.sb.from('user_activity_logs').select('event_type,created_at,pair').gte('created_at', sinceIso(days)!).limit(5000);
  const ev = new Map<string, number>();
  for (const l of logs ?? []) ev.set(l.event_type, (ev.get(l.event_type) ?? 0) + 1);

  const result = {
    period_days: days, total: rows.length,
    revenge_trading: { count: revenge.length, pnl: round(revenge.reduce((s, t) => s + t.pnl, 0)), trades: revenge.slice(0, 5).map((t) => brief(t, ctx.tz)) },
    rule_breaking: { count: broken.length, loss_cost: brokenCost, by_rule: Object.fromEntries(ruleMiss) },
    emotional_leaks: moods,
    overtrading_days: overDays,
    unlogged_or_incomplete: { count: unlogged.length, ids: unlogged.slice(0, 10).map((t) => t.id) },
    telemetry: Object.fromEntries(ev),
  };
  const worst = [...revenge, ...broken.filter((t) => t.pnl < 0)].sort((x, y) => x.pnl - y.pnl);
  const uniq = [...new Map(worst.map((t) => [t.id, t])).values()];
  const blocks: UIBlock[] = [{
    type: 'stats_grid', title: 'Хатогиҳои рафторӣ', items: [
      { label: 'Revenge', value: `${revenge.length}`, tone: revenge.length ? 'neg' : 'pos' },
      { label: 'Нархи вайронкунӣ', value: fmtMoney(brokenCost), tone: brokenCost < 0 ? 'neg' : 'neutral' },
      { label: 'Overtrading', value: `${overDays.length} рӯз`, tone: overDays.length ? 'neg' : 'pos' },
      { label: 'Сабти нопурра', value: `${unlogged.length}`, tone: unlogged.length ? 'neg' : 'pos' },
    ],
  }, ...(await charts(uniq, ctx.userId, 2))];
  return { result, blocks };
}

async function risk(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const pair = (str(a, 'pair') ?? 'XAUUSD').toUpperCase();
  const all = (await loadTrades(ctx, { days: 180 })).filter((t) => t.status === 'CLOSED');
  const today = zonedParts(new Date(), ctx.tz).iso;
  const todays = all.filter((t) => zonedParts(t.opened_at, ctx.tz).iso === today);
  const todayPnl = todays.reduce((s, t) => s + t.pnl, 0);
  const balance = ctx.manualBalance + all.reduce((s, t) => s + t.pnl, 0);
  const limitAbs = (balance * ctx.dailyLossPct) / 100;
  const reasons: string[] = [];
  let score = 10;

  if (todayPnl < 0) {
    const used = limitAbs > 0 ? Math.abs(todayPnl) / limitAbs : 0;
    score += Math.min(40, Math.round(used * 40));
    reasons.push(`Зарари имрӯза ${fmtMoney(todayPnl)} — ${Math.round(used * 100)}% лимити рӯзона`);
  }
  let streak = 0;
  for (const t of [...all].sort((x, y) => y.opened_at.localeCompare(x.opened_at))) { if (t.pnl < 0) streak++; else break; }
  if (streak >= 2) { score += streak * 8; reasons.push(`${streak} зарари пай дар пай`); }

  const mood = str(a, 'current_mood');
  if (mood) {
    const m = all.filter((t) => t.mood?.toLowerCase() === mood.toLowerCase());
    if (m.length >= 2) {
      const wr = m.filter((t) => t.pnl > 0).length / m.length;
      const pnl = m.reduce((s, t) => s + t.pnl, 0);
      if (wr < 0.45 || pnl < 0) { score += 18; reasons.push(`Ҳолати «${mood}»: WR ${Math.round(wr * 100)}%, ${fmtMoney(pnl, true)}`); }
    }
  }
  const sess = str(a, 'current_session') as Session | undefined;
  if (sess) {
    const s = all.filter((t) => t.session === sess && t.pair === pair);
    if (s.length >= 2 && s.reduce((x, t) => x + t.pnl, 0) < 0) { score += 12; reasons.push(`Сессияи ${SESSION_LABELS[sess]} дар ${pair} манфӣ аст`); }
  }
  const dir = str(a, 'planned_direction');
  if (dir) {
    const d = all.filter((t) => t.pair === pair && t.direction === dir);
    if (d.length >= 3 && d.filter((t) => t.pnl > 0).length / d.length < 0.4) { score += 10; reasons.push(`${dir} дар ${pair}: WR паст`); }
  }
  for (const tag of (Array.isArray(a.planned_tags) ? a.planned_tags : []) as string[]) {
    const tt = all.filter((t) => t.tags?.includes(tag));
    if (tt.length >= 2 && tt.reduce((x, t) => x + t.pnl, 0) < 0) { score += 6; reasons.push(`Тег ${tag} натиҷаи манфӣ дорад`); }
  }
  if (todays.length >= 4) { score += 10; reasons.push(`Имрӯз аллакай ${todays.length} савдо`); }
  score = Math.min(100, score);
  const level = score >= 60 ? 'high' : score >= 35 ? 'medium' : 'low';
  if (!reasons.length) reasons.push('Нишонаи хатари баланд ёфт нашуд');
  const suggestion = level === 'high' ? 'Танаффус гиред ва имрӯз савдо накунед.' : level === 'medium' ? 'Ҳаҷмро нисф кунед ва танҳо сетапи A+ бигиред.' : 'Мувофиқи нақша бо риски ≤ 1% амал кунед.';
  return {
    result: { pair, score, level, reasons, today_pnl: round(todayPnl), daily_limit: round(-limitAbs), loss_streak: streak },
    blocks: [{ type: 'risk_card', level, score, title: `Хатар: ${pair}${dir ? ` ${dir}` : ''}`, reasons, suggestion }],
  };
}

async function similar(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const tfArg = str(a, 'timeframe');
  const r = await findSimilar(ctx.sb, ctx.userId, { tradeId: str(a, 'trade_id'), pair: str(a, 'pair')?.toUpperCase(), timeframe: isTimeframe(tfArg) ? tfArg : undefined });
  return {
    result: { count: r.items.length, items: r.items.map((x) => ({ ...x, sparkline: undefined })) },
    blocks: r.items.length ? [{ type: 'similarity_cards', base_trade_id: r.base ?? undefined, items: r.items.map((i) => ({ ...i, sparkline: i.sparkline.slice(-16) })) }] : [],
  };
}

async function day(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const date = str(a, 'date_iso') ?? zonedParts(new Date(), ctx.tz).iso;
  const from = new Date(Date.parse(`${date}T00:00:00Z`) - 14 * 3600_000).toISOString();
  const to = new Date(Date.parse(`${date}T23:59:59Z`) + 14 * 3600_000).toISOString();
  let q = ctx.sb.from('trades').select(COLS).gte('opened_at', from).lte('opened_at', to).order('opened_at');
  if (str(a, 'pair')) q = q.eq('pair', str(a, 'pair')!.toUpperCase());
  const { data, error } = await q;
  if (error) throw error;
  const rows = (data ?? []).map(norm).filter((t) => zonedParts(t.opened_at, ctx.tz).iso === date);
  const pnl = round(rows.reduce((s, t) => s + t.pnl, 0));
  const blocks: UIBlock[] = [{
    type: 'trade_day_card', date, pnl, count: rows.length,
    trades: rows.map((t) => ({ id: t.id, pair: t.pair, direction: t.direction, time: fmtTime(t.opened_at, ctx.tz), pnl: t.pnl, rr: t.rr, mood: t.mood })),
  }, ...(await charts(rows, ctx.userId, 4))];
  return { result: { date, pnl, count: rows.length, trades: rows.map((t) => brief(t, ctx.tz)) }, blocks };
}

// ------------------------------------------------------------------ trader tools
const LIVE_COLS = 'id,pair,direction,status,order_type,entry_price,sl,tp,lot,opened_at';

async function marketChart(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const pair = (str(a, 'pair') ?? 'XAUUSD').toUpperCase();
  const inst = await getInstrument(pair);
  if (!inst) return { result: { error: `instrument ${pair} not found` }, blocks: [] };
  const tfs = (Array.isArray(a.timeframes) && a.timeframes.length ? (a.timeframes as string[]) : ['H4', 'H1', 'M15', 'M5']).filter(isTimeframe).slice(0, 4) as Timeframe[];
  const { data: live } = await ctx.sb.from('trades').select(LIVE_COLS).eq('pair', pair).in('status', ['OPEN', 'PENDING']);
  const levels: Level[] = [];
  for (const t of live ?? []) {
    const pend = t.status === 'PENDING';
    levels.push({ price: Number(t.entry_price), label: `${pend ? 'LIMIT' : 'ENTRY'} ${t.direction}`, color: pend ? '#9AA0AB' : '#ECEEF2', dashed: true });
    if (t.sl != null) levels.push({ price: Number(t.sl), label: 'SL', color: '#E05A5A', dashed: true });
    if (t.tp != null) levels.push({ price: Number(t.tp), label: 'TP', color: '#3ECF8E', dashed: true });
  }
  const frames = await Promise.all(tfs.map(async (tf) => {
    try {
      const r = await getCandles({ symbol: pair, tf, limit: 200, userId: ctx.userId });
      const img = await chartPng(r.candles, { title: `${pair} ${tf}`, decimals: r.decimals, levels });
      return { tf, structure: structure(r.candles, r.decimals), img, decimals: r.decimals, candles: r.candles };
    } catch (e) { return { tf, error: (e as Error).message, img: null, structure: null, decimals: 2, candles: [] as Candle[] }; }
  }));
  const main = frames.find((f) => f.candles.length) ;
  const blocks: UIBlock[] = [];
  const open = (live ?? [])[0];
  if (main && main.candles.length) {
    blocks.push({
      type: 'inline_chart', symbol: pair, timeframe: main.tf, decimals: main.decimals, candles: main.candles.slice(-90),
      trade: open ? { id: open.id, direction: open.direction, entry: Number(open.entry_price), exit: null, sl: open.sl == null ? null : Number(open.sl), tp: open.tp == null ? null : Number(open.tp), pnl: 0, opened_at: Math.floor(Date.parse(open.opened_at) / 1000), closed_at: null }
        : { id: '', direction: 'BUY', entry: main.candles.at(-1)!.close, exit: null, sl: null, tp: null, pnl: 0, opened_at: main.candles.at(-1)!.time, closed_at: null },
    } as UIBlock);
  }
  return {
    result: { pair, utc_now: new Date().toISOString(), frames: frames.map((f) => ({ timeframe: f.tf, structure: f.structure, error: (f as { error?: string }).error, image_attached: !!f.img })), open_positions_and_orders: live ?? [] },
    blocks,
    images: frames.filter((f) => f.img).map((f) => ({ label: `${pair} ${f.tf}`, url: f.img! })),
  };
}

function stat(rows: TradeRow[]) {
  const n = rows.length; if (!n) return { trades: 0 };
  const wins = rows.filter((t) => t.pnl > 0).length;
  const net = rows.reduce((s, t) => s + t.pnl, 0);
  return { trades: n, win_rate_pct: round((wins / n) * 100, 1), net_pnl: round(net), expectancy: round(net / n), avg_r: round(rows.reduce((s, t) => s + t.rr, 0) / n, 2) };
}

async function strategyEdge(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const all = (await loadTrades(ctx, { days: int(a, 'days'), limit: 5000 })).filter((t) => t.status === 'CLOSED');
  const pair = str(a, 'pair')?.toUpperCase(); const dir = str(a, 'direction'); const ses = str(a, 'session'); const mood = str(a, 'mood');
  const tags = (Array.isArray(a.tags) ? (a.tags as string[]) : []).map((t) => t.toLowerCase().replace(/^#/, ''));
  const hasTag = (t: TradeRow) => tags.some((x) => t.tags.some((y) => y.toLowerCase().replace(/^#/, '') === x));
  const by = <K extends string>(f: (t: TradeRow) => K | null | undefined) => {
    const m = new Map<string, TradeRow[]>();
    for (const t of all) { const k = f(t); if (k) m.set(k, [...(m.get(k) ?? []), t]); }
    return [...m.entries()].map(([k, v]) => ({ key: k, ...stat(v) })).filter((x) => x.trades >= 2).sort((x, y) => (y.expectancy ?? 0) - (x.expectancy ?? 0));
  };
  const combined = all.filter((t) => (!pair || t.pair === pair) && (!dir || t.direction === dir) && (!ses || t.session === ses) && (!mood || t.mood === mood) && (!tags.length || hasTag(t)));
  return {
    result: {
      overall: stat(all),
      filters: {
        pair: pair ? stat(all.filter((t) => t.pair === pair)) : undefined,
        direction: dir ? stat(all.filter((t) => t.direction === dir)) : undefined,
        session: ses ? stat(all.filter((t) => t.session === ses)) : undefined,
        mood: mood ? stat(all.filter((t) => t.mood === mood)) : undefined,
        tags: tags.length ? stat(all.filter(hasTag)) : undefined,
        all_conditions_combined: stat(combined),
      },
      by_mood: by((t) => t.mood), by_tag: (() => { const m = new Map<string, TradeRow[]>(); for (const t of all) for (const g of t.tags) m.set(g, [...(m.get(g) ?? []), t]); return [...m.entries()].map(([k, v]) => ({ key: k, ...stat(v) })).filter((x) => x.trades >= 2).sort((x, y) => (y.expectancy ?? 0) - (x.expectancy ?? 0)); })(),
      by_session: by((t) => t.session), by_direction: by((t) => t.direction),
      discipline: { full: stat(all.filter((t) => t.discipline_score >= 100)), broken: stat(all.filter((t) => t.discipline_score < 100)) },
      note: 'Small samples (<10 trades) are weak evidence — say so.',
    },
    blocks: [],
  };
}

async function placeTrade(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const pair = (str(a, 'pair') ?? '').toUpperCase();
  const num = (k: string) => (typeof a[k] === 'number' && Number.isFinite(a[k]) ? (a[k] as number) : typeof a[k] === 'string' && Number.isFinite(Number(a[k])) ? Number(a[k]) : undefined);
  const { data: last } = await ctx.sb.from('trades').select('lot,leverage').order('created_at', { ascending: false }).limit(1);
  const { data: prof } = await ctx.sb.from('profiles').select('default_leverage').eq('id', ctx.userId).maybeSingle();
  const orderType = str(a, 'order_type') === 'limit' ? 'limit' : 'market';
  const input = TradeCreateSchema.parse({
    pair, direction: str(a, 'direction'), timeframe: str(a, 'timeframe') ?? 'M15', entry_price: num('entry_price'), sl: num('sl') ?? null, tp: num('tp') ?? null,
    lot: num('lot') ?? Number(last?.[0]?.lot ?? 0.1), leverage: int(a, 'leverage') ?? Number(last?.[0]?.leverage ?? prof?.default_leverage ?? 500),
    status: orderType === 'limit' ? 'PENDING' : 'OPEN', order_type: orderType, opened_at: new Date().toISOString(),
    note: str(a, 'note') ?? '', mood: str(a, 'mood') ?? null, tags: Array.isArray(a.tags) ? (a.tags as string[]).slice(0, 10) : [],
  });
  const row = await buildTradeRow(ctx.userId, input, { source: 'manual' });
  const { data, error } = await ctx.sb.from('trades').insert(row).select(COLS).single();
  if (error) return { result: { error: error.message }, blocks: [] };
  const t = norm(data);
  const b = await chartBlock(t, ctx.userId);
  return { result: { placed: brief(t, ctx.tz), order_type: orderType, auto_execution: 'SL/TP (and limit fill) are executed automatically by the server' }, blocks: b ? [b] : [] };
}

async function closeTrade(a: Args, ctx: ToolCtx): Promise<ToolOut> {
  const id = str(a, 'trade_id') ?? '';
  const { data: cur } = await ctx.sb.from('trades').select('*').eq('id', id).maybeSingle();
  if (!cur) return { result: { error: 'trade not found' }, blocks: [] };
  if (cur.status === 'PENDING') {
    const { error } = await ctx.sb.from('trades').delete().eq('id', id);
    return { result: error ? { error: error.message } : { cancelled: id }, blocks: [] };
  }
  if (cur.status !== 'OPEN') return { result: { error: 'trade is already closed' }, blocks: [] };
  const inst = await getInstrument(cur.pair);
  const exit = inst ? await livePrice(inst) : null;
  if (exit == null) return { result: { error: 'no live price' }, blocks: [] };
  const merged = TradeCreateSchema.parse({ ...cur, entry_price: Number(cur.entry_price), sl: cur.sl == null ? null : Number(cur.sl), tp: cur.tp == null ? null : Number(cur.tp), lot: Number(cur.lot), commission: Number(cur.commission), swap: Number(cur.swap), exit_price: exit, status: 'CLOSED', opened_at: new Date(cur.opened_at).toISOString(), closed_at: new Date().toISOString(), note: cur.note ?? '' });
  const row = await buildTradeRow(ctx.userId, merged);
  const upd: Record<string, unknown> = { ...row, close_reason: 'manual' }; delete upd.user_id;
  const { data, error } = await ctx.sb.from('trades').update(upd).eq('id', id).select(COLS).single();
  if (error) return { result: { error: error.message }, blocks: [] };
  const t = norm(data); const b = await chartBlock(t, ctx.userId);
  return { result: { closed: brief(t, ctx.tz) }, blocks: b ? [b] : [] };
}
