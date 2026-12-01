'use client';
/**
 * Ҳолати AI-чат (глобалӣ): ҳангоми баромадан аз экрани AI нигоҳ дошта мешавад
 * (то пурра бастани барнома). Ҷавоб дар сервер дар фон идома меёбад; ҳангоми
 * бозгашт паёмҳо аз база бо пурсиши даврӣ навсозӣ мешаванд.
 */
import { create } from 'zustand';
import type { UIBlock } from '@tj/shared';
import { api, streamSSE, ApiError } from '@/lib/client/api';
import { getLang, t } from '@/lib/i18n';
import { useApp } from './app';

export interface Conv { id: string; title: string; category: string; updated_at: string; status: 'idle' | 'generating' | 'stopping'; unread: boolean }
export interface Att { name: string; mime: string; data_url?: string; text?: string; preview?: string }
export interface Msg {
  id?: string; role: 'user' | 'assistant'; content: string;
  attachments?: Array<{ name: string; mime: string; preview?: string }>;
  ui_blocks?: UIBlock[]; status?: string; pending?: boolean;
  delivery?: 'sending' | 'sent' | 'failed';
}

interface AIState {
  convs: Conv[]; active: string | null; msgs: Msg[]; streaming: boolean; remoteGenerating: boolean;
  loadConvs: () => Promise<void>;
  open: (id: string) => Promise<void>;
  newChat: () => void;
  send: (text: string, atts: Att[]) => Promise<void>;
  stop: () => Promise<void>;
  remove: (id: string) => Promise<void>;
}

let abortCtl: AbortController | null = null;
let pollTimer: ReturnType<typeof setTimeout> | null = null;

export const useAI = create<AIState>((set, get) => ({
  convs: [], active: null, msgs: [], streaming: false, remoteGenerating: false,

  loadConvs: async () => {
    try { const r = await api<{ items: Conv[] }>('/api/ai/conversations'); set({ convs: r.items }); } catch { /* офлайн */ }
  },

  open: async (id) => {
    abortCtl?.abort(); abortCtl = null;
    set({ active: id, msgs: [], streaming: false });
    const load = async () => {
      if (get().active !== id) return;
      try {
        const r = await api<{ messages: Msg[]; status: string }>(`/api/ai/conversations/${id}`);
        if (get().active !== id || get().streaming) return;
        const generating = r.status === 'generating' || r.status === 'stopping';
        set({ msgs: r.messages.map((m) => ({ ...m, pending: generating && m.status === 'streaming', delivery: m.role === 'user' ? 'sent' : undefined })), remoteGenerating: generating });
        // Ҷавоб дар фон ҳанӯз меояд → ҳар 1.5с навсозӣ
        if (generating) { pollTimer = setTimeout(load, 1500); } else { void get().loadConvs(); }
      } catch { /* */ }
    };
    if (pollTimer) clearTimeout(pollTimer);
    await load();
    set((s) => ({ convs: s.convs.map((c) => (c.id === id ? { ...c, unread: false } : c)) }));
  },

  newChat: () => {
    if (pollTimer) clearTimeout(pollTimer);
    set({ active: null, msgs: [], remoteGenerating: false, streaming: false });
  },

  send: async (text, atts) => {
    if (get().streaming) return;
    const app = useApp.getState();
    const userMsg: Msg = { role: 'user', content: text, attachments: atts.map((a) => ({ name: a.name, mime: a.mime, preview: a.preview })), delivery: 'sending' };
    const reply: Msg = { role: 'assistant', content: '', ui_blocks: [], pending: true };
    set((s) => ({ msgs: [...s.msgs, userMsg, reply], streaming: true }));
    const ctl = new AbortController(); abortCtl = ctl;
    const startConv = get().active;
    // Паёми охирин дар ҳамин сӯҳбат (агар корбар чатро иваз кунад — навсозӣ қатъ мешавад)
    const patchLast = (f: (m: Msg) => Msg) => set((s) => {
      if (s.active !== convRef.id) return s;
      const c = [...s.msgs]; const i = c.length - 1; if (i >= 0) c[i] = f(c[i]!); return { msgs: c };
    });
    const convRef = { id: startConv };
    try {
      await streamSSE('/api/ai/chat', {
        conversation_id: startConv, message: text,
        attachments: atts.map(({ name, mime, data_url, text: tx }) => ({ name, mime, data_url, text: tx })),
        context: { pair: app.activePair, trade_id: app.selectedTradeId ?? undefined, view: 'ai', lang: getLang() },
      }, (ev, data) => {
        if (ev === 'meta') {
          const d = data as { conversation_id: string; title: string };
          if (get().active === convRef.id) set({ active: d.conversation_id });
          convRef.id = d.conversation_id;
          // Паём ба сервер расид → «✓»
          set((s) => ({ msgs: s.msgs.map((m) => (m === userMsg || (m.role === 'user' && m.delivery === 'sending') ? { ...m, delivery: 'sent' } : m)) }));
          void get().loadConvs();
        } else if (ev === 'delta') patchLast((m) => ({ ...m, content: m.content + (data as { text: string }).text, status: undefined }));
        else if (ev === 'status') patchLast((m) => ({ ...m, status: (data as { label: string }).label }));
        else if (ev === 'block') patchLast((m) => ({ ...m, ui_blocks: [...(m.ui_blocks ?? []), data as UIBlock] }));
        else if (ev === 'error') patchLast((m) => ({ ...m, content: m.content || (data as { message: string }).message }));
      }, ctl.signal);
    } catch (e) {
      if (!ctl.signal.aborted) {
        set((s) => ({ msgs: s.msgs.map((m) => (m.role === 'user' && m.delivery === 'sending' ? { ...m, delivery: 'failed' } : m)) }));
        patchLast((m) => ({ ...m, content: m.content || (e instanceof ApiError ? t(e.message) : t('Пайвастшавӣ қатъ шуд')) }));
      }
    } finally {
      patchLast((m) => ({ ...m, pending: false, status: undefined }));
      if (abortCtl === ctl) abortCtl = null;
      set({ streaming: false });
      void get().loadConvs();
    }
  },

  stop: async () => {
    const id = get().active;
    abortCtl?.abort(); abortCtl = null;
    set({ streaming: false });
    if (id) { try { await api('/api/ai/stop', { method: 'POST', json: { conversation_id: id } }); } catch { /* */ } }
    setTimeout(() => { if (get().active === id && id) void get().open(id); }, 1200);
  },

  remove: async (id) => {
    set((s) => ({ convs: s.convs.filter((c) => c.id !== id) }));
    if (get().active === id) get().newChat();
    try { await api(`/api/ai/conversations/${id}`, { method: 'DELETE' }); } catch { void get().loadConvs(); }
  },
}));
