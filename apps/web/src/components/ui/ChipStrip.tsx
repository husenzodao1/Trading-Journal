'use client';
/** Рахи уфуқии ягона (overflow-x-auto) + тугмаи бе ҳошияи «+» дар канори рост */
import { t } from '@/lib/i18n';
import { useRef, useState, type ReactNode } from 'react';
import { Plus } from 'lucide-react';

export function ChipStrip({ children, onAdd, placeholder, mono = false, readOnly = false }: { children: ReactNode; onAdd?: (v: string) => void; placeholder: string; mono?: boolean; readOnly?: boolean }) {
  const [adding, setAdding] = useState(false);
  const input = useRef<HTMLInputElement>(null);
  const commit = () => {
    const v = input.current?.value.trim();
    if (v && onAdd) onAdd(v);
    setAdding(false);
  };
  return (
    <div className="flex min-w-0 items-center gap-2">
      <div className="no-scrollbar flex min-w-0 flex-1 items-center gap-1.5 overflow-x-auto whitespace-nowrap py-0.5" data-h-scroll>
        {children}
      </div>
      {!readOnly && onAdd && (adding ? (
        <input ref={input} autoFocus placeholder={placeholder} maxLength={40}
          onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); commit(); } if (e.key === 'Escape') setAdding(false); }}
          onBlur={commit}
          className={`w-24 shrink-0 rounded-pill border border-emerald bg-canvas px-2 py-1 text-[11px] text-txt-primary ${mono ? 'font-mono' : ''}`} />
      ) : (
        <button type="button" onClick={() => setAdding(true)} title={t("Илова")} aria-label={t("Илова")}
          className="shrink-0 p-1.5 text-txt-secondary transition-colors hover:text-emerald active:scale-90">
          <Plus className="h-3.5 w-3.5" strokeWidth={1.75} />
        </button>
      ))}
    </div>
  );
}

export function Chip({ active, onClick, children: raw, mono = false, tone = 'emerald' }: { active?: boolean; onClick?: () => void; children: ReactNode; mono?: boolean; tone?: 'emerald' | 'amber' | 'muted' }) {
  const children = typeof raw === 'string' ? t(raw) : raw;
  const on = tone === 'amber' ? 'border-amber bg-amber/10 text-amber' : 'border-emerald bg-emerald/10 text-emerald';
  const Tag = onClick ? 'button' : 'span';
  return (
    <Tag type={onClick ? 'button' : undefined} onClick={onClick}
      className={`inline-flex shrink-0 items-center gap-1.5 rounded-pill border px-2.5 py-1 text-[11px] transition-colors ${mono ? 'font-mono' : ''} ${active ? on : 'border-hairline bg-canvas text-txt-secondary hover:text-txt-primary'}`}>
      {children}
    </Tag>
  );
}
