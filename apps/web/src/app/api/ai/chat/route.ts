/** POST /api/ai/chat — ҷавоби AI бо SSE (delta, status, block, done) */
import { parseBody, fail } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { runChatTurn, categorize, fallbackTitle } from '@/lib/ai/chat';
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

  // Сӯҳбат
  let convId = body.conversation_id ?? null;
  let title = '';
  if (convId) {
    const { data } = await sb.from('ai_conversations').select('id,title').eq('id', convId).maybeSingle();
    if (!data) convId = null; else title = data.title;
  }
  if (!convId) {
    title = fallbackTitle(body.message);
    const { data, error } = await sb.from('ai_conversations').insert({ user_id: user.id, title, category: categorize(body.message) }).select('id').single();
    if (error) return fail(error);
    convId = data.id;
  }
  const { data: hist } = await sb.from('ai_messages').select('role,content').eq('conversation_id', convId).in('role', ['user', 'assistant']).order('created_at').limit(30);
  await sb.from('ai_messages').insert({
    conversation_id: convId, user_id: user.id, role: 'user', content: body.message,
    attachments: body.attachments.map((a) => ({ name: a.name, mime: a.mime, preview: a.mime.startsWith('image/') && a.data_url && a.data_url.length < 400_000 ? a.data_url : undefined })),
  });
  void sb.from('user_activity_logs').insert({ user_id: user.id, event_type: 'ai_query', pair: body.context.pair ?? null, metadata: { len: body.message.length, category: categorize(body.message) } });

  const enc = new TextEncoder();
  const abort = new AbortController();
  req.signal.addEventListener('abort', () => abort.abort());

  const stream = new ReadableStream({
    async start(controller) {
      const send = (event: string, data: unknown) => {
        try { controller.enqueue(enc.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)); } catch { /* пӯшида */ }
      };
      send('meta', { conversation_id: convId, title });
      let text = '';
      let blocks: UIBlock[] = [];
      try {
        const r = await runChatTurn(auth, {
          history: (hist ?? []) as Array<{ role: 'user' | 'assistant'; content: string }>,
          message: body.message, attachments: body.attachments, pair: body.context.pair, tradeId: body.context.trade_id,
        }, (ev, data) => {
          if (ev === 'delta') text += (data as { text: string }).text;
          if (ev === 'block') blocks.push(data as UIBlock);
          send(ev, data);
        }, abort.signal);
        text = r.text; blocks = r.blocks;
      } catch (e) {
        if (!abort.signal.aborted) {
          const msg = e instanceof AIUnavailableError ? 'AI ҳоло танзим нашудааст. Калиди AI_API_KEY лозим аст.' : 'Хатогӣ дар AI. Лутфан дубора кӯшиш кунед.';
          console.error('[ai]', e);
          send('error', { message: msg });
          if (!text) text = msg;
        }
      }
      const { data: saved } = await sb.from('ai_messages').insert({ conversation_id: convId, user_id: user.id, role: 'assistant', content: text, ui_blocks: blocks }).select('id').single();
      await sb.from('ai_conversations').update({ updated_at: new Date().toISOString() }).eq('id', convId);
      send('done', { message_id: saved?.id ?? null });
      try { controller.close(); } catch { /* */ }
    },
    cancel() { abort.abort(); },
  });

  return new Response(stream, { headers: { 'Content-Type': 'text/event-stream; charset=utf-8', 'Cache-Control': 'no-cache, no-transform', Connection: 'keep-alive', 'X-Accel-Buffering': 'no' } });
}
