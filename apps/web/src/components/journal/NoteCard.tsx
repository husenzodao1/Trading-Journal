'use client';
/**
 * Карти заметка бо хатҳои 1px байни бахшҳо (охирин бе хат):
 *   Сарлавҳа (+ қулф) │ #Тегҳо │ Ҳолати равонӣ │ Интизом │ Матн.
 * Савдои имрӯза ва қулфнашуда — таҳриршаванда; гузашта/қулфшуда — танҳо хондан.
 */
import { useEffect, useRef, useState } from 'react';
import { Lock, LockOpen, Plus, Check, Circle, ImagePlus, X, Loader2 } from 'lucide-react';
import { disciplineScore } from '@tj/shared';
import { useApp, isEditable, type Trade } from '@/store/app';
import { api, ApiError } from '@/lib/client/api';
import { uploadScreenshot, signedUrls } from '@/lib/client/media';
import { track } from '@/lib/client/telemetry';
import { ChipStrip, Chip } from '../ui/ChipStrip';
import { t, sortLabels } from '@/lib/i18n';

function Section({ children, last = false }: { children: React.ReactNode; last?: boolean }) {
  return <div className={last ? 'pt-3' : 'border-b border-hairline py-3'}>{children}</div>;
}
function Label({ children }: { children: React.ReactNode }) {
  return <span className="mb-1.5 block text-[10px] text-txt-muted">{children}</span>;
}

export function useSignedUrls(paths: string[]) {
  const [urls, setUrls] = useState<Record<string, string>>({});
  const key = paths.join('|');
  useEffect(() => {
    const list = key ? key.split('|') : [];
    if (list.length) signedUrls(list).then(setUrls).catch(() => {}); else setUrls({});
  }, [key]);
  return urls;
}

export function NoteCard({ trade }: { trade: Trade }) {
  const { profile, taxonomies, upsertTrade, showToast, set } = useApp();
  const [saving, setSaving] = useState(0);
  const tz = profile?.timezone;
  const editable = isEditable(trade, tz);
  const [expanded, setExpanded] = useState(false);
  const [draft, setDraft] = useState(trade.note);
  const [busy, setBusy] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const urls = useSignedUrls(trade.screenshot_paths);
  useEffect(() => { setExpanded(false); setDraft(trade.note); }, [trade.id, trade.note]);

  const opts = (type: 'tag' | 'mood' | 'rule') => taxonomies.filter((t) => t.type === type).map((t) => t.label);

  const patch = async (p: Partial<Trade>, okMsg?: string) => {
    const prev = trade;
    upsertTrade({ ...trade, ...p });
    setSaving((n) => n + 1);
    try {
      const r = await api<{ trade: Trade }>(`/api/trades/${trade.id}`, { method: 'PATCH', json: p });
      upsertTrade(r.trade);
      if (okMsg) showToast(okMsg);
    } catch (e) {
      upsertTrade(prev);
      showToast(e instanceof ApiError ? e.message : t('Хатогӣ'), 'err');
    } finally { setSaving((n) => n - 1); }
  };
  const closeTrade = async () => {
    setSaving((n) => n + 1);
    try {
      const r = await api<{ trade: Trade }>(`/api/trades/${trade.id}`, { method: 'PATCH', json: { status: 'CLOSED' } });
      upsertTrade(r.trade); showToast(t('Савдо баста шуд'));
      track('trade_close', { pair: trade.pair, trade_id: trade.id });
    } catch (e) { showToast(e instanceof ApiError ? e.message : t('Хатогӣ'), 'err'); }
    finally { setSaving((n) => n - 1); }
  };
  const addTaxonomy = async (type: 'tag' | 'mood' | 'rule', label: string) => {
    try {
      const r = await api<{ item: { id: string; type: 'tag' | 'mood' | 'rule'; label: string; sort_order: number } }>('/api/taxonomies', { method: 'POST', json: { type, label } });
      if (!taxonomies.some((t) => t.id === r.item.id)) set({ taxonomies: [...useApp.getState().taxonomies, r.item] });
      return r.item.label;
    } catch { return type === 'tag' && !label.startsWith('#') ? `#${label}` : label; }
  };

  const toggleTag = (tag: string) => patch({ tags: trade.tags.includes(tag) ? trade.tags.filter((t) => t !== tag) : [...trade.tags, tag] });
  const setMood = (m: string) => patch({ mood: trade.mood === m ? null : m });
  const toggleRule = (label: string) => {
    const all = [...new Set([...opts('rule'), ...trade.discipline_rules.map((r) => r.label)])];
    const checked = new Set(trade.discipline_rules.filter((r) => r.checked).map((r) => r.label));
    if (checked.has(label)) checked.delete(label); else checked.add(label);
    patch({ discipline_rules: all.map((l) => ({ label: l, checked: checked.has(l) })) });
  };
  const lock = async () => {
    setSaving((n) => n + 1);
    try { const r = await api<{ trade: Trade }>(`/api/trades/${trade.id}/lock`, { method: 'POST' }); upsertTrade(r.trade); showToast(t("Қулф карда шуд")); track('trade_lock', { pair: trade.pair, trade_id: trade.id }); }
    catch (e) { showToast(e instanceof ApiError ? e.message : t('Хатогӣ'), 'err'); }
    finally { setSaving((n) => n - 1); }
  };
  const saveNote = async () => { setExpanded(false); if (draft.trim() !== trade.note) { await patch({ note: draft.trim() }, t("Заметка сабт шуд")); track('note_edit', { pair: trade.pair, trade_id: trade.id, metadata: { len: draft.length } }); } };
  const onFile = async (f?: File) => {
    if (!f) return;
    setBusy(true);
    try { const path = await uploadScreenshot(trade.id, f); await patch({ screenshot_paths: [...trade.screenshot_paths, path] }, t("Скриншот илова шуд")); }
    catch (e) { showToast((e as Error).message, 'err'); }
    finally { setBusy(false); if (fileRef.current) fileRef.current.value = ''; }
  };

  const checkedRules = trade.discipline_rules.filter((r) => r.checked).map((r) => r.label);
  const discPct = trade.discipline_rules.length ? trade.discipline_score : disciplineScore(checkedRules, opts('rule'));
  const thumbs = (removable: boolean) => trade.screenshot_paths.length ? (
    <div className="no-scrollbar flex items-center gap-2 overflow-x-auto" data-h-scroll>
      {trade.screenshot_paths.map((p) => (
        <div key={p} className="relative shrink-0">
          {urls[p] ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={urls[p]} alt="" onClick={() => set({ lightbox: urls[p]! })} className="h-12 w-16 cursor-pointer rounded-ctl border border-hairline object-cover transition-colors hover:border-emerald" />
          ) : <div className="h-12 w-16 animate-pulse rounded-ctl border border-hairline bg-elevated" />}
          {removable && <button type="button" aria-label={t("Нест")} onClick={() => patch({ screenshot_paths: trade.screenshot_paths.filter((x) => x !== p) })} className="absolute -right-1.5 -top-1.5 flex h-4 w-4 items-center justify-center rounded-full border border-hairline bg-surface text-txt-secondary hover:text-danger"><X className="h-2.5 w-2.5" strokeWidth={2} /></button>}
        </div>
      ))}
    </div>
  ) : null;

  return (
    <div className="mx-3 flex flex-col rounded-card border border-hairline bg-surface px-4 sm:mx-4 xl:mx-0">
      <Section>
        <div className="flex items-center justify-between">
          <span className="flex items-center gap-2 text-xs font-semibold text-txt-primary">{t('Заметка')}{(saving > 0 || busy) && <Loader2 className="h-3.5 w-3.5 animate-spin text-emerald" aria-label={t('Сабт...')} />}</span>
          <div className="flex items-center gap-2">
          {editable && trade.status === 'OPEN' && (
            <button type="button" onClick={closeTrade} disabled={saving > 0} className="rounded-pill border border-hairline px-2.5 py-0.5 text-[11px] text-txt-secondary transition-colors hover:border-emerald hover:text-emerald disabled:opacity-50">{t('Бастан')}</button>
          )}
          {editable
            ? <button type="button" onClick={lock} title={t("Қулф кардан")} aria-label={t("Қулф кардан")} className="p-0.5 text-txt-secondary transition-colors hover:text-emerald active:scale-90"><LockOpen className="h-4 w-4" strokeWidth={1.5} /></button>
            : <span title={t("Тағйирнопазир")}><Lock className="h-4 w-4 text-txt-muted" strokeWidth={1.5} /></span>}
          </div>
        </div>
      </Section>
      <Section>
        <Label>{t("#Тегҳо")}</Label>
        <ChipStrip placeholder={t("#Тег")} mono readOnly={!editable} onAdd={async (v) => { const l = await addTaxonomy('tag', v); if (!trade.tags.includes(l)) patch({ tags: [...trade.tags, l] }); }}>
          {editable
            ? sortLabels([...new Set([...opts('tag'), ...trade.tags])]).map((t) => <Chip key={t} mono active={trade.tags.includes(t)} onClick={() => toggleTag(t)}>{t}</Chip>)
            : trade.tags.length ? sortLabels(trade.tags).map((t) => <Chip key={t} mono active>{t}</Chip>) : <span className="font-mono text-[11px] text-txt-muted">—</span>}
        </ChipStrip>
      </Section>
      <Section>
        <Label>{t("Ҳолати равонӣ")}</Label>
        <ChipStrip placeholder={t("Ҳолат...")} readOnly={!editable} onAdd={async (v) => { const l = await addTaxonomy('mood', v); patch({ mood: l }); }}>
          {editable
            ? sortLabels([...new Set([...opts('mood'), ...(trade.mood ? [trade.mood] : [])])]).map((m) => <Chip key={m} active={trade.mood === m} onClick={() => setMood(m)}>{m}</Chip>)
            : <Chip active={!!trade.mood}>{trade.mood ?? '—'}</Chip>}
        </ChipStrip>
      </Section>
      <Section>
        <div className="mb-1.5 flex items-center justify-between"><span className="text-[10px] text-txt-muted">{t("Интизом")}</span><span className={`num font-mono text-[10px] ${discPct >= 75 ? 'text-emerald' : 'text-amber'}`}>{discPct}%</span></div>
        <ChipStrip placeholder={t("Қоида...")} readOnly={!editable} onAdd={async (v) => { const l = await addTaxonomy('rule', v); const all = [...new Set([...opts('rule'), ...trade.discipline_rules.map((r) => r.label), l])]; patch({ discipline_rules: all.map((x) => ({ label: x, checked: x === l || checkedRules.includes(x) })) }); }}>
          {sortLabels(editable ? [...new Set([...opts('rule'), ...trade.discipline_rules.map((r) => r.label)])] : trade.discipline_rules.map((r) => r.label)).map((r) => {
            const on = checkedRules.includes(r);
            return <Chip key={r} active={on} tone={!editable && !on ? 'muted' : 'emerald'} onClick={editable ? () => toggleRule(r) : undefined}>{on ? <Check className="h-3 w-3" strokeWidth={1.75} /> : <Circle className="h-3 w-3" strokeWidth={1.75} />}<span>{t(r)}</span></Chip>;
          })}
          {!editable && !trade.discipline_rules.length && <span className="font-mono text-[11px] text-txt-muted">—</span>}
        </ChipStrip>
      </Section>
      <Section last>
        {!editable ? (
          <div className="flex flex-col gap-3 pb-4">
            {thumbs(false)}
            <p className="whitespace-pre-line text-[13px] leading-relaxed text-txt-primary/95">{trade.note || <span className="text-txt-muted">{t("Заметка нест")}</span>}</p>
          </div>
        ) : !expanded ? (
          <div className="pb-4">
            {trade.note ? (
              <button type="button" onClick={() => setExpanded(true)} className="flex w-full items-center justify-between gap-2.5 rounded-ctl border border-hairline bg-canvas p-3 text-left transition-colors hover:border-active">
                <p className="line-clamp-2 flex-1 text-xs leading-relaxed text-txt-primary/90">{trade.note}</p>
                {trade.screenshot_paths[0] && urls[trade.screenshot_paths[0]] && (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={urls[trade.screenshot_paths[0]]} alt="" className="h-8 w-10 shrink-0 rounded border border-hairline object-cover" />
                )}
              </button>
            ) : (
              <button type="button" onClick={() => setExpanded(true)} className="flex w-full items-center justify-center gap-2 rounded-ctl border border-dashed border-hairline bg-canvas/60 px-4 py-3 text-xs text-txt-secondary transition-colors hover:border-emerald hover:text-emerald">
                <Plus className="h-3.5 w-3.5" strokeWidth={1.75} /><span>{t("Заметка")}</span>
              </button>
            )}
          </div>
        ) : (
          <div className="animate-pop flex flex-col gap-3 pb-4">
            <textarea autoFocus value={draft} onChange={(e) => setDraft(e.target.value)} rows={4} maxLength={10000} placeholder={t("Сабаби даромад, сохтори бозор ва хулоса...")}
              className="w-full resize-none rounded-ctl border border-hairline bg-canvas p-3 text-xs leading-relaxed text-txt-primary placeholder:text-txt-muted" />
            <div className="flex items-center justify-between gap-2">
              <div className="flex min-w-0 items-center gap-2">
                <input ref={fileRef} type="file" accept="image/png,image/jpeg,image/webp" className="hidden" onChange={(e) => onFile(e.target.files?.[0])} />
                <button type="button" onClick={() => fileRef.current?.click()} title={t("Иловаи скриншот")} aria-label={t("Иловаи скриншот")} className="shrink-0 p-1.5 text-txt-secondary transition-colors hover:text-emerald">
                  {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : <ImagePlus className="h-4 w-4" strokeWidth={1.5} />}
                </button>
                {thumbs(true)}
              </div>
              <div className="flex shrink-0 items-center gap-2">
                <button type="button" onClick={() => { setExpanded(false); setDraft(trade.note); }} className="rounded-ctl px-2.5 py-1.5 text-[11px] text-txt-secondary transition-colors hover:text-txt-primary">{t("Пӯшидан")}</button>
                <button type="button" onClick={saveNote} className="rounded-ctl bg-emerald px-3.5 py-1.5 text-[11px] font-semibold text-canvas transition-colors hover:bg-emerald-hover">{t("Сабт")}</button>
              </div>
            </div>
          </div>
        )}
      </Section>
    </div>
  );
}
