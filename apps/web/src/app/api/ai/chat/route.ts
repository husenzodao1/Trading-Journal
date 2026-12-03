/**
 * POST /api/ai/chat — ҷавоби AI бо SSE (meta, status, delta, block, done).
 * Генератсия дар ФОН идома меёбад, ҳатто агар корбар аз чат барояд:
 *  • паёми ассистент аз аввал сабт мешавад (status=streaming) ва ҳар 1.5с нав мешавад;
 *  • ai_conversations.status = generating → idle; last_message_at барои «хонданашуда»;
 *  • тавақкуф: POST /api/ai/stop → status=stopping (ҳар 1.5с санҷида мешавад).
 */
import { after } from 'next/server';
import { parseBody, fail } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { runChatTurn, categorize, fallbackTitle, chatTitle } from '@/lib/ai/chat';
import { AIUnavailableError } from '@/lib/ai/provider';
import { AIChatSchema, type UIBlock } from '@tj/shared';

export const dynamic = 'force-dynamic';
export const preferredRegion = 'fra1';
export const maxDuration = 120;

export async function POST(req: Request) {
  let auth, body;
  try {
    auth = await requireUser(req);
    body = await parseBody(req, AIChatSchema);
  } catch (e) { return fail(e); }
  const { sb, user } = auth;
  const lang: 'ru' | 'en' = body.context.lang === 'en' ? 'en' : 'ru';

  let convId = body.conversation_id ?? null;
  let title = '';
  let isNew = false;
  if (convId) {
    const { data } = await sb.from('ai_conversations').select('id,title').eq('id', convId).maybeSingle();
    if (!data) convId = null; else title = data.title;
  }
  if (!convId) {
    title = fallbackTitle(body.message || (body.attachments[0]?.name ?? ''));
    isNew = true;
    const { data, error } = await sb.from('ai_conversations').insert({ user_id: user.id, title, category: categorize(body.message) }).select('id').single();
    if (error) return fail(error);
    convId = data.id as string;
  }
  const { data: hist } = await sb.from('ai_messages').select('role,content').eq('conversation_id', convId).in('role', ['user', 'assistant']).order('created_at').limit(30);
  const { data: userMsg } = await sb.from('ai_messages').insert({
    conversation_id: convId, user_id: user.id, role: 'user', content: body.message,
    attachments: body.attachments.map((a) => ({ name: a.name, mime: a.mime, preview: a.mime.startsWith('image/') && a.data_url && a.data_url.length < 600_000 ? a.data_url : undefined })),
  }).select('id').single();
  const { data: asst } = await sb.from('ai_messages').insert({ conversation_id: convId, user_id: user.id, role: 'assistant', content: '', status: 'streaming' }).select('id').single();
  const now = new Date().toISOString();
  await sb.from('ai_conversations').update({ status: 'generating', updated_at: now, last_read_at: now }).eq('id', convId);
  void sb.from('user_activity_logs').insert({ user_id: user.id, event_type: 'ai_query', pair: body.context.pair ?? null, metadata: { len: body.message.length, lang } });

  const enc = new TextEncoder();
  let ctrl: ReadableStreamDefaultController<Uint8Array> | null = null;
  let clientGone = false;
  const send = (event: string, data: unknown) => {
    if (clientGone || !ctrl) return;
    try { ctrl.enqueue(enc.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)); } catch { clientGone = true; }
  };
  const stream = new ReadableStream<Uint8Array>({
    start(c) { ctrl = c; },
    cancel() { clientGone = true; }, // корбар баромад — генератсия ИДОМА меёбад
  });

  const abort = new AbortController();
  let text = '';
  let blocks: UIBlock[] = [];
  let dirty = false;
  const persist = async (status: string) => {
    dirty = false;
    await sb.from('ai_messages').update({ content: text, ui_blocks: blocks, status }).eq('id', asst!.id);
  };
  const ticker = setInterval(async () => {
    if (dirty) void persist('streaming');
    const { data } = await sb.from('ai_conversations').select('status').eq('id', convId!).maybeSingle();
    if (data?.status === 'stopping') abort.abort();
  }, 1500);

  const job = (async () => {
    send('meta', { conversation_id: convId, title, user_message_id: userMsg?.id ?? null });
    let finalStatus = 'done';
    try {
      const r = await runChatTurn(auth, {
        history: (hist ?? []) as Array<{ role: 'user' | 'assistant'; content: string }>,
        message: body.message, attachments: body.attachments, pair: body.context.pair, tradeId: body.context.trade_id, lang,
      }, (ev, data) => {
        if (ev === 'delta') { text += (data as { text: string }).text; dirty = true; }
        if (ev === 'block') { blocks.push(data as UIBlock); dirty = true; }
        send(ev, data);
      }, abort.signal);
      text = r.text; blocks = r.blocks;
    } catch (e) {
      if (abort.signal.aborted) finalStatus = 'stopped';
      else {
        finalStatus = 'error';
        console.error('[ai]', e);
        const msg = e instanceof AIUnavailableError
          ? (lang === 'ru' ? 'AI не настроен.' : 'AI is not configured.')
          : (lang === 'ru' ? 'Ошибка AI. Попробуйте ещё раз.' : 'AI error. Please try again.');
        send('error', { message: msg });
        if (!text) text = msg;
      }
    } finally {
      clearInterval(ticker);
      await persist(finalStatus);
      await sb.from('ai_conversations').update({ status: 'idle', updated_at: new Date().toISOString(), last_message_at: new Date().toISOString(), ...(clientGone ? {} : { last_read_at: new Date(Date.now() + 1000).toISOString() }) }).eq('id', convId!);
      send('done', { message_id: asst?.id ?? null, status: finalStatus });
      // A short topic title (not the first words of the message), in the conversation's language
      const msgCount = (hist?.length ?? 0) + 2;
      if ((isNew || msgCount <= 4) && finalStatus === 'done') {
        const t = await chatTitle(body.message, text).catch(() => null);
        if (t) await sb.from('ai_conversations').update({ title: t }).eq('id', convId!);
      }
      try { (ctrl as ReadableStreamDefaultController<Uint8Array> | null)?.close(); } catch { /* */ }
    }
  })();
  after(() => job); // функсия то анҷоми ҷавоб зинда мемонад

  return new Response(stream, { headers: { 'Content-Type': 'text/event-stream; charset=utf-8', 'Cache-Control': 'no-cache, no-transform', Connection: 'keep-alive', 'X-Accel-Buffering': 'no' } });
}
