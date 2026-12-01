'use client';
/**
 * Экрани 4 — AI-таҳлилгари пурраэкран.
 *  • Ҳолат дар store-и глобалӣ: ҳангоми баромадан ва бозгашт чати охирин нигоҳ дошта мешавад.
 *  • Ҷавоб дар фон идома меёбад; дар таърих: нуқтаи сабз — нав, нуқтаи хокистарранги чашмакзананда — ҷавоб омода мешавад.
 *  • Нест кардан: қаторро ба рост кашед (блоки сурх) — то охир кашед.
 */
import { useEffect, useMemo, useRef, useState } from 'react';
import { SquarePen, Search, Sparkles, Plus, ArrowUp, Square, Copy, FileText, X, Loader2, Check, Trash2, AlertCircle } from 'lucide-react';
import { fmtDateHeader, zonedParts } from '@tj/shared';
import { useApp } from '@/store/app';
import { useAI, type Att, type Conv, type Msg } from '@/store/ai';
import { compressImage, fileToDataUrl } from '@/lib/client/media';
import { useDrawerGesture, applyDrawer, DRAWER_W } from '@/hooks/useDrawerGesture';
import { t } from '@/lib/i18n';
import { SidebarIcon } from '../ui/misc';
import { Block } from './Blocks';
import { Markdown } from './Markdown';

export function AIView() {
  const { profile, aiDrawerOpen, set, showToast } = useApp();
  const ai = useAI();
  const tz = profile?.timezone;
  const [input, setInput] = useState('');
  const [atts, setAtts] = useState<Att[]>([]);
  const [q, setQ] = useState('');
  const scroller = useRef<HTMLDivElement>(null);
  const ta = useRef<HTMLTextAreaElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const drawerRef = useRef<HTMLElement>(null);
  const bdRef = useRef<HTMLDivElement>(null);
  const stick = useRef(true);

  useDrawerGesture({
    enabled: () => { const s = useApp.getState(); return s.view === 'ai' && !s.lightbox; },
    isOpen: () => useApp.getState().aiDrawerOpen,
    setOpen: (o) => useApp.getState().set({ aiDrawerOpen: o }),
    drawer: () => drawerRef.current, backdrop: () => bdRef.current,
  });
  useEffect(() => { applyDrawer(drawerRef.current, bdRef.current, aiDrawerOpen); }, [aiDrawerOpen]);
  useEffect(() => () => set({ aiDrawerOpen: false }), [set]);

  // Рӯйхати чатҳо: дар аввал ва ҳар 3с, вақте ки ягон ҷавоб омода мешавад ё таърих кушода аст
  useEffect(() => { void useAI.getState().loadConvs(); }, []);
  const anyGenerating = ai.convs.some((c) => c.status !== 'idle');
  useEffect(() => {
    if (!anyGenerating && !aiDrawerOpen) return;
    const iv = setInterval(() => void useAI.getState().loadConvs(), 3000);
    return () => clearInterval(iv);
  }, [anyGenerating, aiDrawerOpen]);

  // Худкор ба поён (агар корбар боло нарафта бошад)
  const last = ai.msgs[ai.msgs.length - 1];
  useEffect(() => {
    const el = scroller.current;
    if (el && stick.current) requestAnimationFrame(() => { el.scrollTop = el.scrollHeight; });
  }, [ai.msgs.length, last?.content.length, last?.ui_blocks?.length]);
  useEffect(() => { stick.current = true; const el = scroller.current; if (el) el.scrollTop = el.scrollHeight; }, [ai.active]);

  const send = () => {
    const text = input.trim();
    if ((!text && !atts.length) || ai.streaming) return;
    stick.current = true;
    void ai.send(text, atts);
    setInput(''); setAtts([]);
    if (ta.current) ta.current.style.height = 'auto';
  };

  const onFiles = async (files: FileList | null) => {
    if (!files) return;
    const next: Att[] = [];
    for (const f of Array.from(files).slice(0, 5 - atts.length)) {
      try {
        if (f.type.startsWith('image/')) { const blob = await compressImage(f, 1400, 0.8); const url = await fileToDataUrl(blob); next.push({ name: f.name, mime: 'image/webp', data_url: url, preview: url }); }
        else if (f.size < 400_000) next.push({ name: f.name, mime: f.type || 'text/plain', text: await f.text() });
        else showToast(t('Файл хеле калон аст'), 'err');
      } catch { showToast(t('Файл хонда нашуд'), 'err'); }
    }
    setAtts((a) => [...a, ...next]);
    if (fileRef.current) fileRef.current.value = '';
  };

  const groups = useMemo(() => {
    const s = q.trim().toLowerCase();
    const f = ai.convs.filter((c) => !s || c.title.toLowerCase().includes(s));
    const m = new Map<string, Conv[]>();
    for (const c of f) { const k = zonedParts(c.updated_at, tz).iso; m.set(k, [...(m.get(k) ?? []), c]); }
    return [...m.values()];
  }, [ai.convs, q, tz]);
  const title = ai.convs.find((c) => c.id === ai.active)?.title ?? '';
  const busy = ai.streaming || ai.remoteGenerating;

  return (
    <div className="fixed inset-0 z-50 flex flex-col overflow-hidden bg-canvas">
      <div ref={bdRef} onClick={() => set({ aiDrawerOpen: false })} className="fixed inset-0 z-30 bg-canvas" style={{ display: 'none', opacity: 0 }} />
      <aside ref={drawerRef} className="drawer-gpu fixed inset-y-0 left-0 z-40 flex w-[280px] flex-col border-r border-hairline bg-surface" style={{ transform: `translate3d(-${DRAWER_W}px,0,0)` }}>
        <div className="flex-1 overflow-y-auto overflow-x-hidden">
          {!groups.length && <div className="p-6 text-center text-xs text-txt-muted">{t('Чат ёфт нашуд')}</div>}
          {groups.map((items) => (
            <div key={items[0]!.id}>
              <div className="border-b border-hairline bg-canvas px-4 py-2 font-mono text-[10px] tracking-wide text-txt-muted">{fmtDateHeader(items[0]!.updated_at, tz)}</div>
              {items.map((c) => (
                <SwipeRow key={c.id} onDelete={() => void ai.remove(c.id)}>
                  <button type="button" onClick={() => { set({ aiDrawerOpen: false }); void ai.open(c.id); }}
                    className={`relative flex w-full items-center gap-2.5 border-b border-hairline px-4 py-3 text-left ${c.id === ai.active ? 'bg-elevated' : 'bg-surface'}`}>
                    {c.id === ai.active && <span className="absolute bottom-0 left-0 top-0 w-[2px] bg-emerald" />}
                    <span className="flex h-2 w-2 shrink-0 items-center justify-center">
                      {c.status !== 'idle' ? <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-txt-secondary" title={t('Ҷавоб омода мешавад')} />
                        : c.unread ? <span className="h-1.5 w-1.5 rounded-full bg-emerald" title={t('Паёми нав')} /> : null}
                    </span>
                    <span className={`min-w-0 flex-1 truncate text-xs ${c.id === ai.active || c.unread ? 'font-medium text-txt-primary' : 'text-txt-secondary'}`}>{c.title}</span>
                  </button>
                </SwipeRow>
              ))}
            </div>
          ))}
        </div>
        <div className="shrink-0 border-t border-hairline p-3">
          <div className="relative flex items-center">
            <Search className="pointer-events-none absolute left-2.5 h-3.5 w-3.5 text-txt-muted" strokeWidth={1.5} />
            <input value={q} onChange={(e) => setQ(e.target.value)} placeholder={t('Ҷустуҷӯ дар таърих...')} className="w-full rounded-ctl border border-hairline bg-canvas py-2 pl-8 pr-3 text-xs text-txt-primary placeholder:text-txt-muted" />
          </div>
        </div>
      </aside>

      <header className="z-10 flex h-12 shrink-0 items-center justify-between border-b border-hairline bg-canvas px-4">
        <button type="button" onClick={() => set({ aiDrawerOpen: !aiDrawerOpen })} aria-label={t('Таърихи чат')} className="shrink-0 p-1 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90"><SidebarIcon open={aiDrawerOpen} /></button>
        <span className="truncate px-3 text-xs font-medium text-txt-secondary">{ai.msgs.length ? title : ''}</span>
        <button type="button" onClick={() => { ai.newChat(); set({ aiDrawerOpen: false }); }} aria-label={t('Чати нав')} title={t('Чати нав')} className="shrink-0 p-1 text-txt-secondary transition-colors hover:text-emerald active:scale-90"><SquarePen className="h-[18px] w-[18px]" strokeWidth={1.5} /></button>
      </header>

      <div ref={scroller} onScroll={(e) => { const el = e.currentTarget; stick.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80; }} className="flex-1 overflow-y-auto px-4">
        {!ai.msgs.length ? (
          <div className="flex h-full flex-col items-center justify-center px-3 text-center">
            <Sparkles className="mb-4 h-7 w-7 text-emerald/85" strokeWidth={1.5} />
            <p className="max-w-xs text-[15px] font-medium leading-snug text-txt-primary">{t('Хуш омадед. Таҳлили савдоро оғоз кунед.')}</p>
          </div>
        ) : (
          <div className="mx-auto flex max-w-2xl flex-col gap-6 py-5">
            {ai.msgs.map((m, i) => (m.role === 'user' ? <UserBubble key={m.id ?? `u${i}`} m={m} /> : <AssistantMsg key={m.id ?? `a${i}`} m={m} />))}
          </div>
        )}
      </div>

      <div className="shrink-0 bg-canvas px-3 pb-[max(12px,env(safe-area-inset-bottom))] pt-2">
        <div className="mx-auto max-w-2xl rounded-card border border-hairline bg-surface transition-colors focus-within:border-active">
          {!!atts.length && (
            <div className="flex flex-wrap gap-2 px-3 pt-2.5">{atts.map((a, k) => (
              <div key={k} className="relative">
                {a.preview
                  // eslint-disable-next-line @next/next/no-img-element
                  ? <img src={a.preview} alt="" className="h-12 w-12 rounded-ctl border border-hairline object-cover" />
                  : <span className="flex h-12 items-center gap-1.5 rounded-ctl border border-hairline bg-canvas px-2.5 font-mono text-[11px] text-txt-secondary"><FileText className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span className="max-w-[100px] truncate">{a.name}</span></span>}
                <button type="button" onClick={() => setAtts((x) => x.filter((_, j) => j !== k))} aria-label={t('Нест')} className="absolute -right-1.5 -top-1.5 flex h-4 w-4 items-center justify-center rounded-full border border-hairline bg-surface text-txt-secondary hover:text-danger"><X className="h-2.5 w-2.5" strokeWidth={2} /></button>
              </div>
            ))}</div>
          )}
          <div className="flex items-end gap-1 px-1.5 py-1.5">
            <input ref={fileRef} type="file" multiple accept="image/*,.csv,.txt,.json" className="hidden" onChange={(e) => onFiles(e.target.files)} />
            <button type="button" onClick={() => fileRef.current?.click()} title={t('Иловаи файл')} aria-label={t('Иловаи файл')} className="flex h-8 w-8 shrink-0 items-center justify-center text-txt-secondary transition-colors hover:text-txt-primary active:scale-90"><Plus className="h-[18px] w-[18px]" strokeWidth={1.5} /></button>
            <textarea ref={ta} rows={1} value={input} placeholder={t('Савол ё таҳлил...')} maxLength={8000}
              onChange={(e) => { setInput(e.target.value); e.target.style.height = 'auto'; e.target.style.height = `${Math.min(140, e.target.scrollHeight)}px`; }}
              onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing && window.innerWidth >= 768) { e.preventDefault(); send(); } }}
              className="max-h-[140px] min-h-8 flex-1 resize-none border-none bg-transparent py-[7px] text-[14px] leading-[18px] text-txt-primary placeholder:text-txt-secondary focus:outline-none" />
            <button type="button" onClick={() => (busy ? void ai.stop() : send())} title={busy ? t('Бас') : t('Фиристодан')} aria-label={busy ? t('Бас') : t('Фиристодан')}
              disabled={!busy && !input.trim() && !atts.length}
              className="flex h-8 w-8 shrink-0 items-center justify-center rounded-ctl bg-emerald text-canvas transition-all hover:bg-emerald-hover active:scale-90 disabled:opacity-40">
              {busy ? <Square className="h-3 w-3" fill="currentColor" strokeWidth={2} /> : <ArrowUp className="h-4 w-4" strokeWidth={2.25} />}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}

function UserBubble({ m }: { m: Msg }) {
  const set = useApp((s) => s.set);
  const images = m.attachments?.filter((a) => a.preview) ?? [];
  const files = m.attachments?.filter((a) => !a.preview) ?? [];
  return (
    <div className="flex flex-col items-end gap-1">
      <div className="max-w-[85%] overflow-hidden rounded-card border border-hairline bg-surface">
        {!!images.length && (
          <div className={`grid gap-0.5 ${images.length > 1 ? 'grid-cols-2' : ''}`}>
            {images.map((a, k) => (
              // eslint-disable-next-line @next/next/no-img-element
              <img key={k} src={a.preview} alt="" onClick={() => set({ lightbox: a.preview! })} className="max-h-56 w-full cursor-pointer object-cover" />
            ))}
          </div>
        )}
        {!!files.length && <div className="flex flex-wrap gap-2 px-3 pt-2.5">{files.map((a, k) => <span key={k} className="flex items-center gap-1.5 rounded-pill border border-hairline bg-canvas px-2.5 py-1 font-mono text-[11px] text-txt-secondary"><FileText className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span className="max-w-[140px] truncate">{a.name}</span></span>)}</div>}
        {m.content && <div className="whitespace-pre-line px-4 py-2.5 text-[14.5px] leading-relaxed text-txt-primary">{m.content}</div>}
      </div>
      <span className="flex h-3.5 items-center pr-1 text-txt-muted" aria-live="polite">
        {m.delivery === 'sending' && <Loader2 className="h-3 w-3 animate-spin" aria-label={t('Фиристода мешавад')} />}
        {m.delivery === 'sent' && <Check className="h-3 w-3 text-emerald" strokeWidth={2.25} aria-label={t('Фиристода шуд')} />}
        {m.delivery === 'failed' && <AlertCircle className="h-3 w-3 text-danger" aria-label={t('Фиристода нашуд')} />}
      </span>
    </div>
  );
}

function AssistantMsg({ m }: { m: Msg }) {
  const showToast = useApp((s) => s.showToast);
  return (
    <div className="w-full">
      {m.status && <div className="mb-2 flex items-center gap-2 text-xs text-txt-secondary"><Loader2 className="h-3.5 w-3.5 animate-spin" />{t(m.status)}</div>}
      {m.pending && !m.content && !m.status && <div className="flex gap-1 py-2">{[0, 1, 2].map((k) => <span key={k} className="h-1.5 w-1.5 animate-pulse rounded-full bg-txt-muted" style={{ animationDelay: `${k * 150}ms` }} />)}</div>}
      {m.content && <Markdown text={m.content} />}
      {!!m.ui_blocks?.length && <div className="mt-4 flex flex-col gap-3">{m.ui_blocks.map((b, k) => <Block key={k} b={b} />)}</div>}
      {!m.pending && m.content && (
        <div className="mt-2"><button type="button" onClick={() => { void navigator.clipboard?.writeText(m.content); showToast(t('Нусха гирифта шуд')); }} title={t('Нусхабардорӣ')} aria-label={t('Нусхабардорӣ')} className="p-1 text-txt-muted transition-colors hover:text-emerald"><Copy className="h-3.5 w-3.5" strokeWidth={1.5} /></button></div>
      )}
    </div>
  );
}

/** Қатор бо кашидан ба рост: блоки сурх пайдо мешавад; то охир (≥ 55% ё зуд) → нест */
function SwipeRow({ children, onDelete }: { children: React.ReactNode; onDelete: () => void }) {
  const row = useRef<HTMLDivElement>(null);
  const content = useRef<HTMLDivElement>(null);
  const red = useRef<HTMLDivElement>(null);
  const st = useRef<{ x: number; y: number; lx: number; lt: number; dx: number; lock: 'h' | 'v' | null; id: number } | null>(null);
  const moved = useRef(false);
  const [gone, setGone] = useState(false);

  const apply = (dx: number, anim = 0) => {
    const c = content.current, r = red.current;
    if (!c || !r) return;
    c.style.transition = anim ? `transform ${anim}ms cubic-bezier(0.22,1,0.36,1)` : 'none';
    r.style.transition = anim ? `width ${anim}ms cubic-bezier(0.22,1,0.36,1), opacity ${anim}ms` : 'none';
    c.style.transform = `translate3d(${dx}px,0,0)`;
    r.style.width = `${Math.max(0, dx)}px`;
    r.style.opacity = dx > 4 ? '1' : '0';
  };
  const onDown = (e: React.PointerEvent) => { moved.current = false; st.current = { x: e.clientX, y: e.clientY, lx: e.clientX, lt: performance.now(), dx: 0, lock: null, id: e.pointerId }; };
  const onMove = (e: React.PointerEvent) => {
    const s = st.current; if (!s || e.pointerId !== s.id) return;
    const dx = e.clientX - s.x, dy = e.clientY - s.y;
    if (!s.lock) {
      if (Math.abs(dx) > 8 && Math.abs(dx) > Math.abs(dy) * 1.3) { s.lock = 'h'; moved.current = true; row.current?.setPointerCapture(e.pointerId); }
      else if (Math.abs(dy) > 8) { st.current = null; return; }
      else return;
    }
    s.dx = Math.max(0, dx); s.lx = e.clientX; s.lt = performance.now();
    apply(s.dx);
  };
  const onUp = (e: React.PointerEvent) => {
    const s = st.current; st.current = null;
    if (!s || s.lock !== 'h') return;
    const w = row.current?.offsetWidth ?? 280;
    const v = (e.clientX - s.lx) / Math.max(1, performance.now() - s.lt);
    if (s.dx > w * 0.55 || (v > 0.6 && s.dx > 40)) {
      apply(w, 180);
      setTimeout(() => { setGone(true); onDelete(); }, 190);
    } else apply(0, 220);
  };
  if (gone) return null;
  return (
    <div ref={row} className="relative touch-pan-y overflow-hidden" data-no-drawer-swipe onPointerDown={onDown} onPointerMove={onMove} onPointerUp={onUp} onPointerCancel={() => { st.current = null; apply(0, 200); }}
      onClickCapture={(e) => { if (moved.current) { e.stopPropagation(); moved.current = false; } }}>
      <div ref={red} className="absolute inset-y-0 left-0 flex items-center overflow-hidden bg-danger pl-4 text-white" style={{ width: 0, opacity: 0 }}>
        <Trash2 className="h-4 w-4 shrink-0" strokeWidth={1.75} />
      </div>
      <div ref={content} className="relative">{children}</div>
    </div>
  );
}
