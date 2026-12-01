'use client';
/**
 * Экрани 4 — AI-таҳлилгари пурраэкран (сарлавҳа ва навигатсияи поён пинҳон).
 * Drawer-и таърих: ҷустуҷӯ + категория + гурӯҳбандӣ аз рӯи сана (БЕ аватар/ҳисоб).
 * Воридот: textarea-и худкор-баландшаванда, «+» барои расм/файл, тугмаи Фиристодан/Бас.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { SquarePen, Search, SlidersHorizontal, Sparkles, Plus, ArrowUp, Square, Copy, Trash2, FileText, X, Loader2 } from 'lucide-react';
import { fmtDateHeader, zonedParts, type UIBlock } from '@tj/shared';
import { useApp } from '@/store/app';
import { api, streamSSE, ApiError } from '@/lib/client/api';
import { compressImage, fileToDataUrl } from '@/lib/client/media';
import { useDrawerGesture, applyDrawer, DRAWER_W } from '@/hooks/useDrawerGesture';
import { SidebarIcon } from '../ui/misc';
import { Block } from './Blocks';

interface Conv { id: string; title: string; category: string; updated_at: string }
interface Msg { id?: string; role: 'user' | 'assistant'; content: string; attachments?: Array<{ name: string; mime: string; preview?: string }>; ui_blocks?: UIBlock[]; status?: string; pending?: boolean }
interface Att { name: string; mime: string; data_url?: string; text?: string; preview?: string }
const CATS = ['all', 'Таҳлил', 'Равонӣ', 'Стратегия'] as const;

export function AIView() {
  const { activePair, selectedTradeId, profile, aiDrawerOpen, set, showToast } = useApp();
  const tz = profile?.timezone;
  const [convs, setConvs] = useState<Conv[]>([]);
  const [active, setActive] = useState<string | null>(null);
  const [msgs, setMsgs] = useState<Msg[]>([]);
  const [input, setInput] = useState('');
  const [atts, setAtts] = useState<Att[]>([]);
  const [streaming, setStreaming] = useState(false);
  const [q, setQ] = useState('');
  const [cat, setCat] = useState<(typeof CATS)[number]>('all');
  const [showCat, setShowCat] = useState(false);
  const abort = useRef<AbortController | null>(null);
  const scroller = useRef<HTMLDivElement>(null);
  const ta = useRef<HTMLTextAreaElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const drawerRef = useRef<HTMLElement>(null);
  const bdRef = useRef<HTMLDivElement>(null);

  useDrawerGesture({
    enabled: () => { const s = useApp.getState(); return s.view === 'ai' && !s.lightbox; },
    isOpen: () => useApp.getState().aiDrawerOpen,
    setOpen: (o) => useApp.getState().set({ aiDrawerOpen: o }),
    drawer: () => drawerRef.current, backdrop: () => bdRef.current,
  });
  useEffect(() => { applyDrawer(drawerRef.current, bdRef.current, aiDrawerOpen); }, [aiDrawerOpen]);
  useEffect(() => () => { set({ aiDrawerOpen: false }); abort.current?.abort(); }, [set]);

  const loadConvs = useCallback(() => api<{ items: Conv[] }>('/api/ai/conversations').then((r) => setConvs(r.items)).catch(() => {}), []);
  useEffect(() => { void loadConvs(); }, [loadConvs]);

  const scrollDown = () => requestAnimationFrame(() => { const el = scroller.current; if (el) el.scrollTop = el.scrollHeight; });
  const openConv = async (id: string) => {
    abort.current?.abort(); setActive(id); set({ aiDrawerOpen: false });
    try { const r = await api<{ messages: Msg[] }>(`/api/ai/conversations/${id}`); setMsgs(r.messages); scrollDown(); } catch { showToast('Чат бор нашуд', 'err'); }
  };
  const newChat = () => { abort.current?.abort(); setActive(null); setMsgs([]); setInput(''); setAtts([]); set({ aiDrawerOpen: false }); };
  const delConv = async (id: string) => {
    setConvs((c) => c.filter((x) => x.id !== id));
    if (id === active) newChat();
    try { await api(`/api/ai/conversations/${id}`, { method: 'DELETE' }); } catch { void loadConvs(); }
  };

  const send = async (textArg?: string) => {
    const text = (textArg ?? input).trim();
    if ((!text && !atts.length) || streaming) return;
    const sent = atts;
    setInput(''); setAtts([]);
    if (ta.current) ta.current.style.height = 'auto';
    setMsgs((m) => [...m, { role: 'user', content: text, attachments: sent.map((a) => ({ name: a.name, mime: a.mime, preview: a.preview })) }, { role: 'assistant', content: '', ui_blocks: [], pending: true }]);
    scrollDown();
    setStreaming(true);
    const ctrl = new AbortController(); abort.current = ctrl;
    const patchLast = (f: (m: Msg) => Msg) => setMsgs((all) => { const c = [...all]; c[c.length - 1] = f(c[c.length - 1]!); return c; });
    try {
      await streamSSE('/api/ai/chat', {
        conversation_id: active, message: text,
        attachments: sent.map(({ name, mime, data_url, text: t }) => ({ name, mime, data_url, text: t })),
        context: { pair: activePair, trade_id: selectedTradeId ?? undefined, view: 'ai' },
      }, (ev, data) => {
        if (ev === 'meta') { const d = data as { conversation_id: string }; setActive(d.conversation_id); }
        else if (ev === 'delta') { patchLast((m) => ({ ...m, content: m.content + (data as { text: string }).text, status: undefined })); scrollDown(); }
        else if (ev === 'status') patchLast((m) => ({ ...m, status: (data as { label: string }).label }));
        else if (ev === 'block') { patchLast((m) => ({ ...m, ui_blocks: [...(m.ui_blocks ?? []), data as UIBlock] })); scrollDown(); }
        else if (ev === 'error') patchLast((m) => ({ ...m, content: m.content || (data as { message: string }).message }));
      }, ctrl.signal);
    } catch (e) {
      if (!ctrl.signal.aborted) patchLast((m) => ({ ...m, content: m.content || (e instanceof ApiError ? e.message : 'Пайвастшавӣ қатъ шуд') }));
    } finally {
      patchLast((m) => ({ ...m, pending: false, status: undefined }));
      setStreaming(false); abort.current = null; void loadConvs();
    }
  };

  const onFiles = async (files: FileList | null) => {
    if (!files) return;
    const next: Att[] = [];
    for (const f of Array.from(files).slice(0, 5 - atts.length)) {
      try {
        if (f.type.startsWith('image/')) { const blob = await compressImage(f, 1400, 0.8); const url = await fileToDataUrl(blob); next.push({ name: f.name, mime: 'image/webp', data_url: url, preview: url }); }
        else if (f.size < 400_000) next.push({ name: f.name, mime: f.type || 'text/plain', text: await f.text() });
        else showToast('Файл хеле калон аст', 'err');
      } catch { showToast('Файл хонда нашуд', 'err'); }
    }
    setAtts((a) => [...a, ...next]);
    if (fileRef.current) fileRef.current.value = '';
  };

  const groups = useMemo(() => {
    const s = q.trim().toLowerCase();
    const f = convs.filter((c) => (cat === 'all' || c.category === cat) && (!s || c.title.toLowerCase().includes(s)));
    const m = new Map<string, Conv[]>();
    for (const c of f) { const k = zonedParts(c.updated_at, tz).iso; m.set(k, [...(m.get(k) ?? []), c]); }
    return [...m.values()];
  }, [convs, q, cat, tz]);
  const title = convs.find((c) => c.id === active)?.title ?? '';

  return (
    <div className="fixed inset-0 z-50 flex flex-col overflow-hidden bg-canvas">
      <div ref={bdRef} onClick={() => set({ aiDrawerOpen: false })} className="fixed inset-0 z-30 bg-canvas" style={{ display: 'none', opacity: 0 }} />
      <aside ref={drawerRef} className="drawer-gpu fixed inset-y-0 left-0 z-40 flex w-[280px] flex-col border-r border-hairline bg-surface" style={{ transform: `translate3d(-${DRAWER_W}px,0,0)` }}>
        <div className="shrink-0 border-b border-hairline p-3">
          <div className="flex items-center gap-2">
            <div className="relative flex flex-1 items-center">
              <Search className="pointer-events-none absolute left-2.5 h-3.5 w-3.5 text-txt-muted" strokeWidth={1.5} />
              <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Ҷустуҷӯ дар таърих..." className="w-full rounded-ctl border border-hairline bg-canvas py-1.5 pl-8 pr-3 text-xs text-txt-primary placeholder:text-txt-muted" />
            </div>
            <button type="button" onClick={() => setShowCat((v) => !v)} aria-label="Филтр" className="relative shrink-0 p-1.5 text-txt-secondary hover:text-txt-primary active:scale-90">
              <SlidersHorizontal className="h-4 w-4" strokeWidth={1.5} />{cat !== 'all' && <span className="absolute right-1 top-1 h-1.5 w-1.5 rounded-full bg-emerald" />}
            </button>
          </div>
          {showCat && (
            <div className="no-scrollbar mt-2.5 flex items-center gap-1 overflow-x-auto border-t border-hairline pt-2.5" data-h-scroll>
              {CATS.map((c) => <button key={c} type="button" onClick={() => setCat(c)} className={`shrink-0 rounded-pill border px-2 py-0.5 text-[11px] ${cat === c ? 'border-emerald bg-emerald/10 text-emerald' : 'border-hairline text-txt-secondary hover:text-txt-primary'}`}>{c === 'all' ? 'Ҳама' : c}</button>)}
            </div>
          )}
        </div>
        <div className="flex-1 overflow-y-auto">
          {!groups.length && <div className="p-6 text-center text-xs text-txt-muted">Чат ёфт нашуд</div>}
          {groups.map((items) => (
            <div key={items[0]!.id}>
              <div className="border-b border-hairline bg-canvas px-4 py-2 font-mono text-[10px] tracking-wide text-txt-muted">{fmtDateHeader(items[0]!.updated_at, tz)}</div>
              {items.map((c) => (
                <div key={c.id} className={`group relative flex items-center justify-between gap-2 border-b border-hairline px-4 py-3 transition-colors ${c.id === active ? 'bg-elevated/75' : 'hover:bg-elevated/35'}`}>
                  {c.id === active && <span className="absolute bottom-0 left-0 top-0 w-[2px] bg-emerald" />}
                  <button type="button" onClick={() => openConv(c.id)} className={`min-w-0 flex-1 truncate text-left text-xs ${c.id === active ? 'font-medium text-txt-primary' : 'text-txt-secondary'}`}>{c.title}</button>
                  <button type="button" onClick={() => delConv(c.id)} aria-label="Нест кардан" className={`shrink-0 p-0.5 text-txt-muted transition-opacity hover:text-danger ${c.id === active ? 'opacity-100' : 'opacity-0 group-hover:opacity-100 max-lg:opacity-60'}`}><Trash2 className="h-3.5 w-3.5" strokeWidth={1.5} /></button>
                </div>
              ))}
            </div>
          ))}
        </div>
      </aside>

      <header className="z-10 flex h-12 shrink-0 items-center justify-between border-b border-hairline bg-canvas px-4">
        <button type="button" onClick={() => set({ aiDrawerOpen: !aiDrawerOpen })} aria-label="Таърихи чат" className="shrink-0 p-1 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90"><SidebarIcon open={aiDrawerOpen} /></button>
        <span className="truncate px-3 text-xs font-medium text-txt-secondary">{msgs.length ? title : ''}</span>
        <button type="button" onClick={newChat} aria-label="Чати нав" title="Чати нав" className="shrink-0 p-1 text-txt-secondary transition-colors hover:text-emerald active:scale-90"><SquarePen className="h-[18px] w-[18px]" strokeWidth={1.5} /></button>
      </header>

      <div ref={scroller} className="flex-1 overflow-y-auto px-4">
        {!msgs.length ? (
          <div className="flex h-full flex-col items-center justify-center px-3 text-center">
            <Sparkles className="mb-4 h-7 w-7 text-emerald/85" strokeWidth={1.5} />
            <p className="mb-6 max-w-xs text-[15px] font-medium leading-snug text-txt-primary">Хуш омадед. Таҳлили савдоро оғоз кунед.</p>
            <div className="no-scrollbar flex max-w-full items-center gap-2 overflow-x-auto pb-1" data-h-scroll>
              {['Таҳлили хатогиҳо', 'Таърихи савдоҳои ҳафта', 'Беҳтарин сессия', `Ҳисоботи ${activePair}`, `Хатари BUY ${activePair}`].map((p) => (
                <button key={p} type="button" onClick={() => send(p)} className="shrink-0 rounded-ctl border border-hairline bg-surface px-3 py-1.5 text-xs text-txt-secondary transition-colors hover:border-active hover:text-txt-primary">{p}</button>
              ))}
            </div>
          </div>
        ) : (
          <div className="mx-auto flex max-w-2xl flex-col gap-5 py-5">
            {msgs.map((m, i) => m.role === 'user' ? (
              <div key={i} className="flex justify-end">
                <div className="max-w-[85%] rounded-card border border-hairline bg-surface px-4 py-2.5 text-sm leading-relaxed text-txt-primary">
                  {!!m.attachments?.length && <div className="mb-2 flex flex-wrap gap-2">{m.attachments.map((a, k) => a.preview
                    // eslint-disable-next-line @next/next/no-img-element
                    ? <img key={k} src={a.preview} alt="" onClick={() => set({ lightbox: a.preview! })} className="max-h-36 cursor-pointer rounded-ctl border border-hairline object-cover" />
                    : <span key={k} className="flex items-center gap-1.5 rounded-pill border border-hairline bg-canvas px-2.5 py-1 font-mono text-[11px] text-txt-secondary"><FileText className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span className="max-w-[140px] truncate">{a.name}</span></span>)}</div>}
                  <div className="whitespace-pre-line">{m.content}</div>
                </div>
              </div>
            ) : (
              <div key={i} className="w-full text-[14px] leading-relaxed text-txt-primary/95">
                {m.status && <div className="mb-2 flex items-center gap-2 text-xs text-txt-secondary"><Loader2 className="h-3.5 w-3.5 animate-spin" />{m.status}</div>}
                {m.pending && !m.content && !m.status && <div className="flex gap-1 py-2">{[0, 1, 2].map((k) => <span key={k} className="h-1.5 w-1.5 animate-pulse rounded-full bg-txt-muted" style={{ animationDelay: `${k * 150}ms` }} />)}</div>}
                {m.content && <div className="whitespace-pre-line">{m.content}</div>}
                {!!m.ui_blocks?.length && <div className="mt-3 flex flex-col gap-3">{m.ui_blocks.map((b, k) => <Block key={k} b={b} />)}</div>}
                {!m.pending && m.content && <div className="mt-2"><button type="button" onClick={() => { void navigator.clipboard?.writeText(m.content); showToast('Нусха гирифта шуд'); }} title="Нусхабардорӣ" aria-label="Нусхабардорӣ" className="p-1 text-txt-muted transition-colors hover:text-emerald"><Copy className="h-3.5 w-3.5" strokeWidth={1.5} /></button></div>}
              </div>
            ))}
          </div>
        )}
      </div>

      <div className="shrink-0 bg-canvas px-3.5 pb-[max(16px,env(safe-area-inset-bottom))] pt-2">
        <div className="mx-auto flex max-w-2xl flex-col gap-2 rounded-card border border-hairline bg-surface px-3.5 pb-2 pt-2.5 transition-colors focus-within:border-active">
          {!!atts.length && (
            <div className="flex flex-wrap gap-2">{atts.map((a, k) => (
              <div key={k} className="relative">
                {a.preview
                  // eslint-disable-next-line @next/next/no-img-element
                  ? <img src={a.preview} alt="" className="h-12 w-12 rounded-ctl border border-hairline object-cover" />
                  : <span className="flex h-12 items-center gap-1.5 rounded-ctl border border-hairline bg-canvas px-2.5 font-mono text-[11px] text-txt-secondary"><FileText className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span className="max-w-[100px] truncate">{a.name}</span></span>}
                <button type="button" onClick={() => setAtts((x) => x.filter((_, j) => j !== k))} aria-label="Нест" className="absolute -right-1.5 -top-1.5 flex h-4 w-4 items-center justify-center rounded-full border border-hairline bg-surface text-txt-secondary hover:text-danger"><X className="h-2.5 w-2.5" strokeWidth={2} /></button>
              </div>
            ))}</div>
          )}
          <textarea ref={ta} rows={1} value={input} placeholder="Савол ё таҳлил..." maxLength={8000}
            onChange={(e) => { setInput(e.target.value); e.target.style.height = 'auto'; e.target.style.height = `${Math.min(128, e.target.scrollHeight)}px`; }}
            onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); void send(); } }}
            className="max-h-32 w-full resize-none border-none bg-transparent text-sm leading-relaxed text-txt-primary placeholder:text-txt-secondary focus:outline-none" />
          <div className="flex items-center justify-between">
            <input ref={fileRef} type="file" multiple accept="image/*,.csv,.txt,.json" className="hidden" onChange={(e) => onFiles(e.target.files)} />
            <button type="button" onClick={() => fileRef.current?.click()} title="Иловаи файл" aria-label="Иловаи файл" className="p-1.5 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90"><Plus className="h-[18px] w-[18px]" strokeWidth={1.5} /></button>
            <button type="button" onClick={() => (streaming ? abort.current?.abort() : send())} title={streaming ? 'Бас' : 'Фиристодан'} aria-label={streaming ? 'Бас' : 'Фиристодан'}
              className="flex h-8 w-8 items-center justify-center rounded-ctl bg-emerald text-canvas transition-all hover:bg-emerald-hover active:scale-90 disabled:opacity-40" disabled={!streaming && !input.trim() && !atts.length}>
              {streaming ? <Square className="h-3.5 w-3.5" fill="currentColor" strokeWidth={2} /> : <ArrowUp className="h-4 w-4" strokeWidth={2.25} />}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
