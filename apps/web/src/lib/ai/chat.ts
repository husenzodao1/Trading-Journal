/**
 * Оркестратори AI-таҳлилгар:
 *  - контексти пурраи барнома (профил, баланс, PnL-и имрӯза, телеметрия, таксономия);
 *  - то 5 даври tool-calling бо streaming;
 *  - ҳатмӣ: агар савол дар бораи таърихи савдо бошад, чарти inline_chart илова мешавад;
 *  - ҷавоб танҳо бо тоҷикӣ, бе рақамҳои сохта.
 */
import 'server-only';
import { round, zonedParts, fmtMoney, type UIBlock } from '@tj/shared';
import type { AuthCtx } from '../supabase/server';
import { streamChat, type ChatMessage, type ChatContent } from './provider';
import { TOOL_DEFS, TOOL_LABELS, TOOL_LABELS_EN, TRADE_TOOLS, runTool, type ToolCtx } from './tools';

export const HISTORY_RE = /(таърих|истори|history|савдо|трейд|trade|рӯз|дирӯз|имрӯз|ҳафта|моҳ|хато|mistake|ошиб|сделк|buy|sell|харид|фурӯш|даромад|зарар|фоида)/i;

export const MARKET_RE = /(анализ рынка|рынок|market|график|chart|сетап|setup|куда пойд|вход|entry|купил|продал|bought|sold|постав|лимит|limit|закрой|close)/i;

export function categorize(text: string): string {
  if (/(равон|эмоц|ҳиссиёт|fomo|тарс|шитоб|психол|mood|ҳолат|интизом)/i.test(text)) return 'Равонӣ';
  if (/(стратег|сетап|setup|тег|smc|fvg|нақша|монанд)/i.test(text)) return 'Стратегия';
  return 'Таҳлил';
}

export async function buildContext(auth: AuthCtx, pair?: string) {
  const { sb, user } = auth;
  const [{ data: profile }, { data: closed }, { data: offl }, { data: tax }, { data: logs }] = await Promise.all([
    sb.from('profiles').select('*').eq('id', user.id).maybeSingle(),
    sb.from('trades').select('pnl,opened_at,pair').eq('status', 'CLOSED').limit(10000),
    sb.from('offloaded_trades').select('pnl').limit(10000),
    sb.from('user_taxonomies').select('type,label'),
    sb.from('user_activity_logs').select('event_type,pair,created_at').order('created_at', { ascending: false }).limit(60),
  ]);
  const tz = profile?.timezone ?? 'Asia/Dushanbe';
  const manual = Number(profile?.manual_balance ?? 10000);
  const sumPnl = (closed ?? []).reduce((s, t) => s + Number(t.pnl), 0) + (offl ?? []).reduce((s, t) => s + Number(t.pnl), 0);
  const today = zonedParts(new Date(), tz).iso;
  const todayPnl = (closed ?? []).filter((t) => zonedParts(t.opened_at, tz).iso === today).reduce((s, t) => s + Number(t.pnl), 0);
  const pairs = [...new Set((closed ?? []).map((t) => t.pair))];
  const evCounts: Record<string, number> = {};
  for (const l of logs ?? []) evCounts[l.event_type] = (evCounts[l.event_type] ?? 0) + 1;
  const toolCtx: ToolCtx = { sb, userId: user.id, tz, manualBalance: manual, dailyLossPct: Number(profile?.daily_loss_limit_pct ?? 3) };
  const snapshot = {
    today, timezone: tz, active_pair: pair ?? profile?.default_pair ?? 'XAUUSD',
    manual_balance: manual, current_balance: round(manual + sumPnl), today_pnl: round(todayPnl),
    daily_loss_limit_pct: Number(profile?.daily_loss_limit_pct ?? 3), traded_pairs: pairs.slice(0, 30),
    closed_trades: (closed ?? []).length + (offl ?? []).length, offloaded_to_phone: (offl ?? []).length,
    taxonomies: (tax ?? []).reduce<Record<string, string[]>>((a, t) => { (a[t.type] ??= []).push(t.label); return a; }, {}),
    recent_activity: evCounts,
  };
  return { toolCtx, snapshot };
}

function systemPrompt(snapshot: unknown, lang: 'ru' | 'en'): string {
  const ru = lang === 'ru';
  return [
    'You are a professional trader, the user\'s mentor and the analyst of their trading journal.',
    `LANGUAGE: always reply in the same language the user writes in (any language: Russian, English, Tajik, Uzbek, German, …). If the message has no clear language, reply in ${ru ? 'Russian' : 'English'}.`,
    'Rules:',
    '1) Never invent numbers. Every number must come from a tool result; call tools first.',
    '2) Market analysis / "what do you think about X" / entry ideas / checking a setup → ALWAYS call analyze_market_chart. You then receive real chart images of several timeframes: actually LOOK at them (structure, trend, liquidity, key levels, momentum, where SL/TP sit) and combine with the numbers. Top-down: higher timeframe bias → lower timeframe entry.',
    '3) Evaluate against the USER\'S OWN strategy: call strategy_edge (pair, direction, session, tags, mood) and, when relevant, find_similar_chart_setups and detect_behavioral_mistakes. Give an honest probability estimate that the user\'s strategy works here, with the evidence (win rate, expectancy, sample size) and what speaks for/against it, including emotions and tags.',
    '4) If the user states a trade or setup ("I bought gold at 3650, SL 3640, TP 3680", "put a limit sell at …") → call place_trade immediately without asking for confirmation, then confirm briefly what was recorded. Limit → order_type "limit". "Close it" → close_trade. SL/TP and limit fills are executed automatically by the server.',
    '5) History questions (past trades, days, mistakes) → query_trades_and_notes, get_trade_with_chart, get_day_breakdown or detect_behavioral_mistakes. Stats → get_portfolio_stats.',
    '6) Format: professional Markdown — short ### headings, **bold** key numbers, numbered steps for plans, tables for comparisons. Concise, no fluff. Money with $ and 2 decimals. Keep trading terms (BUY, SELL, R:R, PnL, SL, TP) in English. End analyses with a clear plan: bias, entry zone, SL, TP, invalidation.',
    '7) If data is insufficient, say so honestly. This is analysis, not financial advice — but be direct.',
    `App state (JSON): ${JSON.stringify(snapshot)}`,
  ].join('\n');
}

export interface ChatTurnInput {
  history: Array<{ role: 'user' | 'assistant'; content: string }>;
  message: string;
  attachments: Array<{ name: string; mime: string; data_url?: string; text?: string }>;
  pair?: string;
  tradeId?: string;
  lang?: 'ru' | 'en';
}

export async function runChatTurn(
  auth: AuthCtx,
  input: ChatTurnInput,
  emit: (ev: 'status' | 'delta' | 'block', data: unknown) => void,
  signal: AbortSignal,
): Promise<{ text: string; blocks: UIBlock[] }> {
  const { toolCtx, snapshot } = await buildContext(auth, input.pair);

  const parts: Exclude<ChatContent, string> = [];
  let userText = input.message;
  if (input.tradeId) userText += `\n(Selected trade: ${input.tradeId})`;
  for (const a of input.attachments) {
    if (a.text) userText += `\n\n[Файл: ${a.name}]\n${a.text.slice(0, 20000)}`;
  }
  parts.push({ type: 'text', text: userText || 'Analyze' });
  for (const a of input.attachments) if (a.data_url && a.mime.startsWith('image/')) parts.push({ type: 'image_url', image_url: { url: a.data_url } });

  const messages: ChatMessage[] = [
    { role: 'system', content: systemPrompt(snapshot, input.lang ?? 'ru') },
    ...input.history.slice(-16).map((m) => ({ role: m.role, content: m.content }) as ChatMessage),
    { role: 'user', content: parts.length === 1 ? userText || 'Analyze' : parts },
  ];

  const wantsHistory = HISTORY_RE.test(input.message) && !MARKET_RE.test(input.message);
  const blocks: UIBlock[] = [];
  const pushBlock = (b: UIBlock) => { blocks.push(b); emit('block', b); };
  let usedTradeTool = false;
  const images: Array<{ label: string; url: string }> = [];
  let text = '';

  for (let round = 0; round < 5; round++) {
    const r = await streamChat({
      messages, tools: TOOL_DEFS, signal,
      toolChoice: round === 0 && (wantsHistory || MARKET_RE.test(input.message)) ? 'required' : 'auto',
      onDelta: (d) => { text += d; emit('delta', { text: d }); },
    });
    if (!r.toolCalls.length) break;
    messages.push({ role: 'assistant', content: r.content || null, tool_calls: r.toolCalls });
    for (const call of r.toolCalls) {
      emit('status', { tool: call.function.name, label: (input.lang === 'en' ? TOOL_LABELS_EN : TOOL_LABELS)[call.function.name] ?? '…' });
      let args: Record<string, unknown> = {};
      try { args = JSON.parse(call.function.arguments || '{}'); } catch { /* холӣ */ }
      if (input.pair && !args.pair && call.function.name !== 'get_trade_with_chart' && call.function.name !== 'get_portfolio_stats') args.pair = input.pair;
      let out;
      try { out = await runTool(call.function.name, args, toolCtx); } catch (e) { out = { result: { error: (e as Error).message }, blocks: [] }; }
      if (TRADE_TOOLS.has(call.function.name)) usedTradeTool = true;
      out.blocks.forEach(pushBlock);
      messages.push({ role: 'tool', tool_call_id: call.id, content: JSON.stringify(out.result).slice(0, 24000) });
      if (out.images?.length) images.push(...out.images);
    }
    // The model SEES the rendered charts: images go in as a user turn right after the tool results
    if (images.length) {
      messages.push({ role: 'user', content: [{ type: 'text', text: `Chart images from analyze_market_chart: ${images.map((x) => x.label).join(', ')}. Analyze them visually.` }, ...images.map((x) => ({ type: 'image_url' as const, image_url: { url: x.url } }))] });
      images.length = 0;
    }
    if (text) { text += '\n'; }
  }

  // Кафолати ҳатмии чарт барои саволҳои таърихӣ
  if (wantsHistory && !usedTradeTool && !blocks.some((b) => b.type === 'inline_chart')) {
    const out = await runTool('query_trades_and_notes', { pair: input.pair, limit: 3 }, toolCtx).catch(() => null);
    out?.blocks.forEach(pushBlock);
  }
  if (!text.trim()) {
    const msg = input.lang === 'en' ? (blocks.length ? 'Results below.' : 'No data found.') : (blocks.length ? 'Результаты ниже.' : 'Данные не найдены.');
    text = msg; emit('delta', { text: msg });
  }
  return { text: text.trim(), blocks };
}

export const fallbackTitle = (msg: string) => (msg.trim().split(/\s+/).slice(0, 6).join(' ') || 'New chat').slice(0, 60);
export const money = fmtMoney;

/** 2–5 word topic title for the chat history, in the user's language */
export async function chatTitle(question: string, answer: string): Promise<string | null> {
  const r = await streamChat({
    messages: [
      { role: 'system', content: 'Write a short title (2–5 words) that names the TOPIC of this conversation, in the language of the user message. No quotes, no emoji, no trailing period, capitalized like a heading.' },
      { role: 'user', content: `User: ${question.slice(0, 600)}\nAssistant: ${answer.slice(0, 900)}` },
    ],
    maxTokens: 400, signal: AbortSignal.timeout(20000),
  });
  const t = r.content.replace(/["«»*#\n]/g, ' ').replace(/\s+/g, ' ').trim().replace(/[.。]$/, '');
  return t ? t.slice(0, 60) : null;
}
