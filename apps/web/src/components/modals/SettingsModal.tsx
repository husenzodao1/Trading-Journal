'use client';
/** Модали «Танзимот»: баланси дастӣ, лимити рӯзона, плечо, калиди MT5, экспорт/импорт, ҳолати база, баромад */
import { useEffect, useRef, useState } from 'react';
import { Download, FileSpreadsheet, Upload, KeyRound, Copy, Database, Loader2, Languages } from 'lucide-react';
import { useApp } from '@/store/app';
import { api, apiBlob, ApiError } from '@/lib/client/api';
import { t, getLang, setLang, type Lang } from '@/lib/i18n';
import { Modal } from '../ui/misc';
import { InAppSelect } from '../ui/Popover';

const LEVERAGES = [1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000];
interface StorageStatus { ratio: number; level: 'ok' | 'soft' | 'hard'; db_bytes: number; limit_bytes: number; media_bytes: number; offloaded_count: number }

export function SettingsModal() {
  const s = useApp();
  const open = s.settingsOpen;
  const close = () => s.set({ settingsOpen: false });
  const [bal, setBal] = useState('');
  const [limit, setLimit] = useState('');
  const [lev, setLev] = useState(500);
  const [key, setKey] = useState<string | null>(null);
  const [status, setStatus] = useState<StorageStatus | null>(null);
  const [saving, setSaving] = useState(false);
  const importRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!open || !s.profile) return;
    setBal(String(s.profile.manual_balance)); setLimit(String(s.profile.daily_loss_limit_pct)); setLev(s.profile.default_leverage); setKey(null);
    api<StorageStatus>('/api/storage/status').then(setStatus).catch(() => setStatus(null));
  }, [open, s.profile]);

  const save = async () => {
    const b = Number(bal), l = Number(limit);
    if (!(b >= 0) || !(l > 0 && l <= 100)) return s.showToast(t("Қиматҳо нодурустанд"), 'err');
    setSaving(true);
    try {
      const r = await api<{ profile: typeof s.profile }>('/api/profile', { method: 'PATCH', json: { manual_balance: b, daily_loss_limit_pct: l, default_leverage: lev } });
      s.set({ profile: { ...s.profile!, ...r.profile } }); s.showToast(t("Захира шуд")); close();
    } catch (e) { s.showToast(e instanceof ApiError ? e.message : t("Хатогӣ"), 'err'); }
    finally { setSaving(false); }
  };
  const genKey = async () => {
    try { const r = await api<{ key: string }>('/api/profile/sync-key', { method: 'POST' }); setKey(r.key); s.set({ profile: { ...s.profile!, has_sync_key: true } }); }
    catch { s.showToast(t("Калид сохта нашуд"), 'err'); }
  };
  const download = async (fmt: 'json' | 'csv') => {
    try {
      const blob = await apiBlob(`/api/export?format=${fmt}`);
      const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `journal-${new Date().toISOString().slice(0, 10)}.${fmt}`; a.click(); URL.revokeObjectURL(a.href);
    } catch { s.showToast(t("Экспорт иҷро нашуд"), 'err'); }
  };
  const doImport = async (file?: File) => {
    if (!file) return;
    try {
      const j = JSON.parse(await file.text()) as { trades?: unknown[]; taxonomies?: unknown[] };
      const r = await api<{ imported: number; failed: number }>('/api/import', { method: 'POST', json: { trades: j.trades ?? [], taxonomies: j.taxonomies } });
      s.showToast(t('Ворид шуд: {n}', { n: r.imported })); await s.bootstrap();
    } catch { s.showToast(t("Файли JSON нодуруст"), 'err'); }
    finally { if (importRef.current) importRef.current.value = ''; }
  };
  const mb = (b: number) => `${(b / 1048576).toFixed(1)}MB`;

  return (
    <Modal open={open} onClose={close} title={t("Танзимот")} width="max-w-sm" z="z-[75]">
      <div className="flex max-h-[82dvh] flex-col gap-4 overflow-y-auto p-5 text-xs">
        <div>
          <label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Баланси аввалия ($)")}</label>
          <input inputMode="decimal" value={bal} onChange={(e) => setBal(e.target.value.replace(/[^\d.]/g, ''))} className="num w-full rounded-ctl border border-hairline bg-canvas px-3 py-2 font-mono text-txt-primary" />
        </div>
        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Лимити рӯзона (%)")}</label>
            <input inputMode="decimal" value={limit} onChange={(e) => setLimit(e.target.value.replace(/[^\d.]/g, ''))} className="num w-full rounded-ctl border border-hairline bg-canvas px-3 py-2 font-mono text-txt-primary" />
          </div>
          <div>
            <label className="mb-1.5 block text-[11px] text-txt-secondary">{t("Плечои пешфарз")}</label>
            <InAppSelect<number> id="set-lev" value={lev} onChange={setLev} align="right" options={LEVERAGES.map((l) => ({ value: l, label: `1:${l}` }))} className="w-full" buttonClass="w-full px-2.5 py-2 text-xs text-txt-primary" />
          </div>
        </div>
        <button type="button" onClick={save} disabled={saving} className="flex w-full items-center justify-center gap-1.5 rounded-ctl bg-emerald py-2 font-semibold text-canvas transition-colors hover:bg-emerald-hover disabled:opacity-60">{saving && <Loader2 className="h-3.5 w-3.5 animate-spin" />}{t("Захира кардан")}</button>

        <div className="flex flex-col gap-2 border-t border-hairline pt-3">
          <span className="text-[11px] text-txt-secondary">{t("Синхронизатсияи MT5 (ихтиёрӣ)")}</span>
          {key ? (
            <div className="flex items-center gap-2 rounded-ctl border border-emerald/40 bg-canvas px-2.5 py-2">
              <code className="min-w-0 flex-1 truncate font-mono text-[11px] text-emerald">{key}</code>
              <button type="button" onClick={() => { void navigator.clipboard?.writeText(key); s.showToast(t("Нусха гирифта шуд")); }} aria-label={t("Нусха")} className="shrink-0 p-1 text-txt-secondary hover:text-emerald"><Copy className="h-3.5 w-3.5" strokeWidth={1.5} /></button>
            </div>
          ) : (
            <button type="button" onClick={genKey} className="flex items-center justify-center gap-1.5 rounded-ctl border border-hairline bg-canvas px-3 py-2 text-txt-primary transition-colors hover:border-active">
              <KeyRound className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span>{s.profile?.has_sync_key ? t("Калиди навро сохтан") : t("Сохтани калид")}</span>
            </button>
          )}
          {key && <p className="text-[10px] text-txt-muted">{t("Калид танҳо як бор нишон дода мешавад.")}</p>}
        </div>

        <div className="flex flex-col gap-2 border-t border-hairline pt-3">
          <span className="text-[11px] text-txt-secondary">{t("Захира ва воридкунии маълумот")}</span>
          <div className="grid grid-cols-2 gap-2">
            <button type="button" onClick={() => download('json')} className="flex items-center justify-center gap-1.5 rounded-ctl border border-hairline bg-canvas px-3 py-2 text-txt-primary transition-colors hover:border-active"><Download className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span>{t("Экспорт JSON")}</span></button>
            <button type="button" onClick={() => download('csv')} className="flex items-center justify-center gap-1.5 rounded-ctl border border-hairline bg-canvas px-3 py-2 text-txt-primary transition-colors hover:border-active"><FileSpreadsheet className="h-3.5 w-3.5 text-emerald" strokeWidth={1.5} /><span>{t("Экспорт CSV")}</span></button>
          </div>
          <input ref={importRef} type="file" accept=".json,application/json" className="hidden" onChange={(e) => doImport(e.target.files?.[0])} />
          <button type="button" onClick={() => importRef.current?.click()} className="flex w-full items-center justify-center gap-1.5 rounded-ctl border border-hairline bg-canvas px-3 py-2 text-txt-secondary transition-colors hover:border-emerald hover:text-txt-primary"><Upload className="h-3.5 w-3.5" strokeWidth={1.5} /><span>{t("Импорт JSON")}</span></button>
        </div>

        {status && (
          <div className="flex flex-col gap-2 border-t border-hairline pt-3">
            <div className="flex items-center justify-between">
              <span className="flex items-center gap-1.5 text-[11px] text-txt-secondary"><Database className="h-3.5 w-3.5" strokeWidth={1.5} />{t("Ҷои база")}</span>
              <span className={`num font-mono text-[11px] ${status.level === 'hard' ? 'text-danger' : status.level === 'soft' ? 'text-amber' : 'text-txt-secondary'}`}>{(status.ratio * 100).toFixed(1)}%  {mb(status.db_bytes)} / {mb(status.limit_bytes)}</span>
            </div>
            <div className="h-[2px] w-full overflow-hidden rounded-full bg-canvas"><div className={`h-full ${status.level === 'hard' ? 'bg-danger' : status.level === 'soft' ? 'bg-amber' : 'bg-emerald'}`} style={{ width: `${Math.min(100, status.ratio * 100)}%` }} /></div>
            <p className="text-[10px] leading-relaxed text-txt-muted">
              {status.level === 'ok' ? t("Ҷой кофист. Ҳама маълумот дар абр нигоҳ дошта мешавад.") : status.level === 'soft' ? t("База ба пуршавӣ наздик аст: кэши кӯҳнаи шамъҳо худкор тоза мешавад.") : t("База қариб пур аст: барномаи Android савдоҳои хеле кӯҳнаро бо чарт ва скриншот ба телефон интиқол медиҳад.")}
              {status.offloaded_count > 0 && ' ' + t('Дар телефон: {n} савдо.', { n: status.offloaded_count })}
            </p>
          </div>
        )}

        <div className="flex flex-col gap-2 border-t border-hairline pt-3">
          <span className="flex items-center gap-1.5 text-[11px] text-txt-secondary"><Languages className="h-3.5 w-3.5" strokeWidth={1.5} />{t("Забон")}</span>
          <div className="grid grid-cols-2 gap-2">
            {([['tg', t("Тоҷикӣ")], ['ru', t("Русский")]] as Array<[Lang, string]>).map(([l, label]) => (
              <button key={l} type="button" onClick={() => { if (l !== getLang()) setLang(l); }}
                className={`rounded-ctl border px-3 py-2 transition-colors ${getLang() === l ? 'border-emerald bg-emerald/10 text-emerald' : 'border-hairline bg-canvas text-txt-secondary hover:text-txt-primary'}`}>{label}</button>
            ))}
          </div>
        </div>
      </div>
    </Modal>
  );
}
