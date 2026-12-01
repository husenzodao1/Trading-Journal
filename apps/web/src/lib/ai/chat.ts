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
import { TOOL_DEFS, TOOL_LABELS, TRADE_TOOLS, runTool, type ToolCtx } from './tools';

export const HISTORY_RE = /(таърих|истори|history|савдо|трейд|trade|рӯз|дирӯз|имрӯз|ҳафта|моҳ|хато|mistake|ошиб|сделк|buy|sell|харид|фурӯш|даромад|зарар|фоида)/i;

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

function systemPrompt(snapshot: unknown, lang: 'tg' | 'ru'): string {
  const language = lang === 'ru'
    ? 'Ҳамеша танҳо бо забони РУСӢ ҷавоб диҳед (Отвечай строго на русском языке).'
    : 'Ҳамеша танҳо бо забони тоҷикӣ (кириллӣ) ҷавоб диҳед.';
  return [
    `Шумо таҳлилгари касбии журнали савдо ҳастед. ${language} Дақиқ ва объективона.`,
    'Қоидаҳо:',
    '1) Ҳеҷ гоҳ рақам насозед. Ҳар рақам бояд аз натиҷаи абзорҳо бошад; аввал абзорро даъват кунед.',
    '2) Ҳар саволе, ки ба таърихи савдоҳо, савдоҳои мушаххас, рӯзҳои гузашта ё хатогиҳо дахл дорад — ҳатман query_trades_and_notes, get_trade_with_chart, get_day_breakdown ё detect_behavioral_mistakes-ро даъват кунед (чартҳои BUY/SELL худкор нишон дода мешаванд).',
    '3) Барои омор — get_portfolio_stats; барои савдои нақшавӣ — assess_psychological_and_trade_risk; барои монандии чарт — find_similar_chart_setups.',
    '4) Формат — Markdown-и касбӣ: сарлавҳаҳои кӯтоҳ (###), **ғафс** барои рақамҳои муҳим, рӯйхатҳо ва қадамҳои рақамдор (1. 2. 3.) барои тавсияҳо, ҷадвал (| ... |) барои муқоисаи якчанд савдо ё сессия. Абзори хурд ва хонданбоб; бе обиҷоиҳо. Пулро бо $ ва 2 рақами даҳӣ нависед. Истилоҳоти савдо (BUY, SELL, R:R, PnL, Win Rate, SL, TP) англисӣ мемонанд.',
    '5) Агар маълумот кофӣ набошад, ростқавлона гӯед.',
    `Ҳолати ҷории барнома (JSON): ${JSON.stringify(snapshot)}`,
  ].join('\n');
}

export interface ChatTurnInput {
  history: Array<{ role: 'user' | 'assistant'; content: string }>;
  message: string;
  attachments: Array<{ name: string; mime: string; data_url?: string; text?: string }>;
  pair?: string;
  tradeId?: string;
  lang?: 'tg' | 'ru';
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
  if (input.tradeId) userText += `\n(Савдои интихобшуда: ${input.tradeId})`;
  for (const a of input.attachments) {
    if (a.text) userText += `\n\n[Файл: ${a.name}]\n${a.text.slice(0, 20000)}`;
  }
  parts.push({ type: 'text', text: userText || 'Таҳлил кунед' });
  for (const a of input.attachments) if (a.data_url && a.mime.startsWith('image/')) parts.push({ type: 'image_url', image_url: { url: a.data_url } });

  const messages: ChatMessage[] = [
    { role: 'system', content: systemPrompt(snapshot, input.lang ?? 'tg') },
    ...input.history.slice(-16).map((m) => ({ role: m.role, content: m.content }) as ChatMessage),
    { role: 'user', content: parts.length === 1 ? userText || 'Таҳлил кунед' : parts },
  ];

  const wantsHistory = HISTORY_RE.test(input.message);
  const blocks: UIBlock[] = [];
  const pushBlock = (b: UIBlock) => { blocks.push(b); emit('block', b); };
  let usedTradeTool = false;
  let text = '';

  for (let round = 0; round < 5; round++) {
    const r = await streamChat({
      messages, tools: TOOL_DEFS, signal,
      toolChoice: round === 0 && wantsHistory ? 'required' : 'auto',
      onDelta: (d) => { text += d; emit('delta', { text: d }); },
    });
    if (!r.toolCalls.length) break;
    messages.push({ role: 'assistant', content: r.content || null, tool_calls: r.toolCalls });
    for (const call of r.toolCalls) {
      emit('status', { tool: call.function.name, label: TOOL_LABELS[call.function.name] ?? '…' });
      let args: Record<string, unknown> = {};
      try { args = JSON.parse(call.function.arguments || '{}'); } catch { /* холӣ */ }
      if (input.pair && !args.pair && call.function.name !== 'get_trade_with_chart' && call.function.name !== 'get_portfolio_stats') args.pair = input.pair;
      let out;
      try { out = await runTool(call.function.name, args, toolCtx); } catch (e) { out = { result: { error: (e as Error).message }, blocks: [] }; }
      if (TRADE_TOOLS.has(call.function.name)) usedTradeTool = true;
      out.blocks.forEach(pushBlock);
      messages.push({ role: 'tool', tool_call_id: call.id, content: JSON.stringify(out.result).slice(0, 24000) });
    }
    if (text) { text += '\n'; }
  }

  // Кафолати ҳатмии чарт барои саволҳои таърихӣ
  if (wantsHistory && !usedTradeTool && !blocks.some((b) => b.type === 'inline_chart')) {
    const out = await runTool('query_trades_and_notes', { pair: input.pair, limit: 3 }, toolCtx).catch(() => null);
    out?.blocks.forEach(pushBlock);
  }
  if (!text.trim()) {
    const msg = input.lang === 'ru' ? (blocks.length ? 'Результаты ниже.' : 'Данные не найдены.') : (blocks.length ? 'Натиҷаҳо дар поён.' : 'Маълумот ёфт нашуд.');
    text = msg; emit('delta', { text: msg });
  }
  return { text: text.trim(), blocks };
}

export const fallbackTitle = (msg: string) => (msg.trim().split(/\s+/).slice(0, 6).join(' ') || 'Чати нав').slice(0, 60);
export const money = fmtMoney;
