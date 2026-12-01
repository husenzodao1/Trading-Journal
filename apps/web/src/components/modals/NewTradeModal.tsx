'use client';
/** Модали «Сабти нав»: BUY/SELL, нархҳо, лот, плечо, ҳисоби зиндаи Маржа / R:R / PnL */
import { useEffect, useMemo, useRef, useState } from 'react';
import { ImagePlus, X, Loader2, Check, Circle } from 'lucide-react';
import { computeMargin, computeNetPnl, computeRR, fmtMoney, zonedParts, type Instrument } from '@tj/shared';
import { t, sortLabels } from '@/lib/i18n';
import { useApp, type Trade } from '@/store/app';
import { api, ApiError } from '@/lib/client/api';
import { uploadScreenshot, signedUrls } from '@/lib/client/media';
import { track } from '@/lib/client/telemetry';
import { Modal } from '../ui/misc';
import { InAppSelect } from '../ui/Popover';
import { ChipStrip, Chip } from '../ui/ChipStrip';

const LEVERAGES = [1, 2, 5, 10, 20, 25, 50, 100, 200, 300, 500, 1000, 2000];
const num = (s: string) => (s.trim() === '' ? null : Number(s.replace(',', '.')));

export function NewTradeModal() {
  const s = useApp();
  const open = s.newTradeOpen;
  const close = () => s.set({ newTradeOpen: false });
  const inst = s.instrument(s.activePair) as Instrument | undefined;
  const tz = s.profile?.timezone ?? 'Asia/Dushanbe';
  const opts = (t: 'tag' | 'mood' | 'rule') => s.taxonomies.filter((x) => x.type === t).map((x) => x.label);

  const [side, setSide] = useState<'BUY' | 'SELL'>('BUY');
  const [f, setF] = useState({ entry: '', sl: '', tp: '', lot: '0.10', time: '' });
  const [lev, setLev] = useState(500);
  const [tags, setTags] = useState<string[]>([]);
  const [mood, setMood] = useState<string | null>(null);
  const [rules, setRules] = useState<string[]>([]);
  const [note, setNote] = useState('');
  const [shots, setShots] = useState<string[]>([]);
  const [shotUrls, setShotUrls] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [quote, setQuote] = useState<number | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!open) return;
    const p = zonedParts(new Date(), tz);
    setSide('BUY'); setF({ entry: '', sl: '', tp: '', lot: inst?.asset_class === 'stock' ? '10' : '0.10', time: `${p.hh}:${p.mm}` });
    setLev(s.profile?.default_leverage ?? 500); setTags([]); setMood(opts('mood')[0] ?? null); setRules(opts('rule')); setNote(''); setShots([]); setQuote(null);
    api<{ price: number }>(`/api/market/quote?symbol=${s.activePair}`).then((r) => setQuote(r.price)).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);
  useEffect(() => { if (shots.length) signedUrls(shots).then(setShotUrls).catch(() => {}); }, [shots]);

  const dec = inst?.decimals ?? 2;
  const preview = useMemo(() => {
    // Нархи даромад холӣ → нархи ҷорӣ (ҳангоми сабт сервер нархи охиринро мегирад)
    const entry = num(f.entry) ?? quote, lot = num(f.lot);
    if (!inst || !entry || !lot) return { margin: 0, rr: 0, risk: 0 };
    const m = { symbol: inst.symbol, asset_class: inst.asset_class, contract_size: Number(inst.contract_size), direction: side, entry, exit: num(f.tp), sl: num(f.sl), lot, leverage: lev };
    const sl = num(f.sl);
    return { margin: computeMargin(m), rr: num(f.tp) != null ? computeRR(m) : 0, risk: sl != null ? computeNetPnl({ ...m, exit: sl }) : 0 };
  }, [f, side, lev, inst, quote]);

  const openedAtIso = () => {
    // Вақт дар минтақаи корбар → UTC
    const p = zonedParts(new Date(), tz);
    const [hh, mm] = f.time.split(':').map(Number);
    const guess = Date.UTC(p.y, p.m - 1, p.d, hh ?? 0, mm ?? 0);
    const offset = (() => { const z = zonedParts(guess, tz); return Date.UTC(z.y, z.m - 1, z.d, Number(z.hh), Number(z.mm)) - guess; })();
    return new Date(guess - offset).toISOString();
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const entry = num(f.entry), lot = num(f.lot);
    if (entry != null && entry <= 0) return s.showToast(t("Нархи даромад нодуруст аст"), 'err');
    if (!lot || lot <= 0) return s.showToast(t("Ҳаҷм нодуруст аст"), 'err');
    if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(f.time)) return s.showToast(t("Соат бояд ЧЧ:ДД бошад"), 'err');
    const opened = openedAtIso();
    if (Date.parse(opened) > Date.now() + 60_000) return s.showToast(t("Вақт дар оянда буда наметавонад"), 'err');
    setBusy(true);
    try {
      const allRules = [...new Set([...opts('rule'), ...rules])];
      const r = await api<{ trade: Trade }>('/api/trades', { method: 'POST', json: {
        pair: s.activePair, direction: side, timeframe: s.timeframe, entry_price: entry ?? undefined, exit_price: null, sl: num(f.sl), tp: num(f.tp),
        lot, leverage: lev, status: 'OPEN', opened_at: opened, closed_at: null,
        note: note.trim(), mood, tags, discipline_rules: allRules.map((l) => ({ label: l, checked: rules.includes(l) })), screenshot_paths: shots,
      } });
      s.upsertTrade(r.trade); s.selectTrade(r.trade.id); if (s.view !== 'journal') s.setView('journal');
      close(); s.showToast(t("Сабт шуд"));
    } catch (err) { s.showToast(err instanceof ApiError ? err.message : t("Хатогӣ"), 'err'); }
    finally { setBusy(false); }
  };

  const onFile = async (file?: File) => {
    if (!file) return;
    setUploading(true);
    try { const p = await uploadScreenshot(null, file); setShots((x) => [...x, p]); }
    catch (e) { s.showToast((e as Error).message, 'err'); }
    finally { setUploading(false); if (fileRef.current) fileRef.current.value = ''; }
  };
  const addTax = async (type: 'tag' | 'mood' | 'rule', label: string) => {
    try { const r = await api<{ item: { id: string; type: 'tag' | 'mood' | 'rule'; label: string; sort_order: number } }>('/api/taxonomies', { method: 'POST', json: { type, label } }); if (!s.taxonomies.some((t) => t.id === r.item.id)) s.set({ taxonomies: [...useApp.getState().taxonomies, r.item] }); return r.item.label; }
    catch { return label; }
  };

  const field = (k: 'entry' | 'sl' | 'tp', label: string, ph?: string) => (
    <div>
      <label className="mb-1 block text-[11px] text-txt-secondary">{label}</label>
      <input inputMode="decimal" value={f[k]} placeholder={ph} onChange={(e) => setF({ ...f, [k]: e.target.value.replace(/[^\d.,]/g, '') })}
        className="num w-full rounded-ctl border border-hairline bg-canvas px-3 py-2 font-mono text-txt-primary placeholder:text-txt-muted" />
    </div>
  );

  return (
    <Modal open={open} onClose={() => { if (!busy) { track('new_trade_cancel', { pair: s.activePair }); close(); } }} title={t("Сабти нав")} badge={<span className="font-mono text-[11px] text-emerald">{s.activePair}</span>}>
      <form onSubmit={submit} className="flex max-h-[82dvh] flex-col gap-3.5 overflow-y-auto p-5 text-xs">
        <div className="grid grid-cols-2 gap-2">
          {(['BUY', 'SELL'] as const).map((d) => (
            <button key={d} type="button" onClick={() => setSide(d)} className={`rounded-ctl border py-2 font-mono text-xs font-semibold transition-colors ${side === d ? (d === 'BUY' ? 'border-emerald bg-emerald/15 text-emerald' : 'border-danger bg-danger/15 text-danger') : 'border-hairline bg-canvas text-txt-secondary hover:text-txt-primary'}`}>{d}</button>
          ))}
        </div>
        {field('entry', t("Нархи даромад"), quote ? `${t('Ҷорӣ')}: ${quote.toFixed(dec)}` : t('Нархи ҷорӣ'))}
        <div className="grid grid-cols-2 gap-3">{field('sl', 'Stop-Loss')}{field('tp', 'Take-Profit')}</div>
        <div className="grid grid-cols-3 gap-2.5">
          <div>
            <label className="mb-1 block text-[11px] text-txt-secondary">{inst?.asset_class === 'stock' ? t("Саҳмия") : t("Ҳаҷм (Лот)")}</label>
            <input inputMode="decimal" value={f.lot} onChange={(e) => setF({ ...f, lot: e.target.value.replace(/[^\d.,]/g, '') })} className="num w-full rounded-ctl border border-hairline bg-canvas px-2.5 py-2 font-mono text-txt-primary" />
          </div>
          <div>
            <label className="mb-1 block text-[11px] text-txt-secondary">{t("Плечо")}</label>
            <InAppSelect<number> id="m-lev" value={lev} onChange={setLev} options={LEVERAGES.map((l) => ({ value: l, label: `1:${l}` }))} className="w-full" buttonClass="w-full px-2.5 py-2 text-xs text-txt-primary" />
          </div>
          <div>
            <label className="mb-1 block text-[11px] text-txt-secondary">{t("Соат")}</label>
            <input inputMode="numeric" value={f.time} maxLength={5} placeholder={t("ЧЧ:ДД")}
              onChange={(e) => { let v = e.target.value.replace(/[^\d]/g, '').slice(0, 4); if (v.length > 2) v = `${v.slice(0, 2)}:${v.slice(2)}`; setF({ ...f, time: v }); }}
              className="num w-full rounded-ctl border border-hairline bg-canvas px-2.5 py-2 font-mono text-txt-primary" />
          </div>
        </div>
        <div className="num grid grid-cols-3 gap-2 rounded-ctl border border-hairline bg-canvas px-3 py-2.5 font-mono text-[11px]">
          <div><span className="block font-sans text-[10px] text-txt-secondary">{t("Маржа")}</span><span className="font-medium text-txt-primary">{fmtMoney(preview.margin)}</span></div>
          <div><span className="block font-sans text-[10px] text-txt-secondary">R:R</span><span className={`font-medium ${preview.rr >= 0 ? 'text-emerald' : 'text-danger'}`}>{preview.rr >= 0 ? '+' : ''}{preview.rr.toFixed(2)}R</span></div>
          <div className="text-right"><span className="block font-sans text-[10px] text-txt-secondary">{t('Риск')}</span><span className="font-semibold text-danger">{fmtMoney(preview.risk, true)}</span></div>
        </div>
        <div><label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Тегҳо")}</label>
          <ChipStrip mono placeholder={t("#Тег")} onAdd={async (v) => { const l = await addTax('tag', v); setTags((t) => [...new Set([...t, l])]); }}>
            {sortLabels([...new Set([...opts('tag'), ...tags])]).map((t) => <Chip key={t} mono active={tags.includes(t)} onClick={() => setTags((x) => (x.includes(t) ? x.filter((y) => y !== t) : [...x, t]))}>{t}</Chip>)}
          </ChipStrip></div>
        <div><label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Ҳолати равонӣ")}</label>
          <ChipStrip placeholder={t("Ҳолат...")} onAdd={async (v) => setMood(await addTax('mood', v))}>
            {sortLabels([...new Set([...opts('mood'), ...(mood ? [mood] : [])])]).map((m) => <Chip key={m} active={mood === m} onClick={() => setMood(mood === m ? null : m)}>{m}</Chip>)}
          </ChipStrip></div>
        <div><label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Интизом")}</label>
          <ChipStrip placeholder={t("Қоида...")} onAdd={async (v) => { const l = await addTax('rule', v); setRules((r) => [...new Set([...r, l])]); }}>
            {sortLabels([...new Set([...opts('rule'), ...rules])]).map((r) => <Chip key={r} active={rules.includes(r)} onClick={() => setRules((x) => (x.includes(r) ? x.filter((y) => y !== r) : [...x, r]))}>{rules.includes(r) ? <Check className="h-3 w-3" strokeWidth={1.75} /> : <Circle className="h-3 w-3" strokeWidth={1.75} />}<span>{r}</span></Chip>)}
          </ChipStrip></div>
        <div><label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Скриншот")}</label>
          <div className="flex flex-wrap items-center gap-2">
            <input ref={fileRef} type="file" accept="image/png,image/jpeg,image/webp" className="hidden" onChange={(e) => onFile(e.target.files?.[0])} />
            <button type="button" onClick={() => fileRef.current?.click()} className="flex h-10 items-center gap-1.5 rounded-ctl border border-dashed border-hairline px-3 text-[11px] text-txt-secondary transition-colors hover:border-emerald hover:text-emerald">
              {uploading ? <Loader2 className="h-4 w-4 animate-spin" /> : <ImagePlus className="h-4 w-4" strokeWidth={1.5} />}<span>{t("Иловаи расм")}</span>
            </button>
            {shots.map((p) => (
              <div key={p} className="relative">
                {/* eslint-disable-next-line @next/next/no-img-element */}
                {shotUrls[p] ? <img src={shotUrls[p]} alt="" className="h-10 w-14 rounded-ctl border border-hairline object-cover" /> : <div className="h-10 w-14 animate-pulse rounded-ctl bg-elevated" />}
                <button type="button" onClick={() => setShots((x) => x.filter((y) => y !== p))} aria-label={t("Нест")} className="absolute -right-1.5 -top-1.5 flex h-4 w-4 items-center justify-center rounded-full border border-hairline bg-surface text-txt-secondary hover:text-danger"><X className="h-2.5 w-2.5" strokeWidth={2} /></button>
              </div>
            ))}
          </div></div>
        <div><label className="mb-1 block text-[11px] text-txt-secondary">{t("Заметка")}</label>
          <textarea value={note} onChange={(e) => setNote(e.target.value)} rows={2} maxLength={10000} placeholder={t("Сабаби даромад...")} className="w-full resize-none rounded-ctl border border-hairline bg-canvas p-2.5 text-xs text-txt-primary placeholder:text-txt-muted" /></div>
        <div className="flex items-center justify-end gap-2 border-t border-hairline pt-3">
          <button type="button" onClick={close} className="rounded-ctl px-3.5 py-1.5 text-txt-secondary transition-colors hover:text-txt-primary">{t("Бекор")}</button>
          <button type="submit" disabled={busy || uploading} className="flex items-center gap-1.5 rounded-ctl bg-emerald px-4 py-1.5 font-semibold text-canvas transition-colors hover:bg-emerald-hover disabled:opacity-60">{busy && <Loader2 className="h-3.5 w-3.5 animate-spin" />}{t("Сабт")}</button>
        </div>
      </form>
    </Modal>
  );
}
