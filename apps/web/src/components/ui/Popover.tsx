'use client';
/** Popover-и ҳамвори дохили барнома (#14171D, 1px #22262F, rounded-xl, бе соя) — ҷои ҳамаи <select>-ҳои OS */
import { useEffect, useRef, type ReactNode } from 'react';
import { ChevronDown, Check } from 'lucide-react';
import { useApp } from '@/store/app';

export function usePopover(id: string) {
  const open = useApp((s) => s.popover === id);
  const set = useApp((s) => s.set);
  return { open, toggle: () => set({ popover: open ? null : id }), close: () => set({ popover: null }) };
}

export function Popover({ id, anchor, children, align = 'left', width = 'w-48', className = '' }: { id: string; anchor: ReactNode; children: ReactNode; align?: 'left' | 'right'; width?: string; className?: string }) {
  const { open, close } = usePopover(id);
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const onDown = (e: PointerEvent) => { if (ref.current && !ref.current.contains(e.target as Node)) close(); };
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') close(); };
    document.addEventListener('pointerdown', onDown);
    document.addEventListener('keydown', onKey);
    return () => { document.removeEventListener('pointerdown', onDown); document.removeEventListener('keydown', onKey); };
  }, [open, close]);
  return (
    <div ref={ref} className={`relative ${className}`}>
      {anchor}
      {open && (
        <div role="listbox" className={`animate-pop absolute z-50 mt-1.5 ${align === 'right' ? 'right-0' : 'left-0'} ${width} rounded-card border border-hairline bg-surface overflow-hidden`}>
          {children}
        </div>
      )}
    </div>
  );
}

export interface Option<T extends string | number> { value: T; label: string }

/** Интихобгари фишурда (масалан M15 v, 1:500 v) */
export function InAppSelect<T extends string | number>({ id, value, options, onChange, mono = true, align = 'left', className = '', buttonClass = '' }: {
  id: string; value: T; options: Option<T>[]; onChange: (v: T) => void; mono?: boolean; align?: 'left' | 'right'; className?: string; buttonClass?: string;
}) {
  const { open, toggle, close } = usePopover(id);
  const cur = options.find((o) => o.value === value);
  return (
    <Popover id={id} align={align} width="min-w-[120px]" className={className} anchor={
      <button type="button" onClick={toggle} aria-haspopup="listbox" aria-expanded={open}
        className={`flex items-center justify-between gap-1.5 rounded-ctl border bg-canvas transition-colors ${open ? 'border-active' : 'border-hairline hover:border-active'} ${mono ? 'font-mono' : ''} ${buttonClass || 'px-2 py-1 text-[11px]'}`}>
        <span className="truncate">{cur?.label ?? String(value)}</span>
        <ChevronDown className={`h-3 w-3 shrink-0 text-txt-secondary transition-transform ${open ? 'rotate-180' : ''}`} strokeWidth={1.5} />
      </button>
    }>
      <div className="max-h-64 overflow-y-auto py-1">
        {options.map((o) => (
          <button key={String(o.value)} type="button" role="option" aria-selected={o.value === value}
            onClick={() => { onChange(o.value); close(); }}
            className={`flex w-full items-center justify-between gap-3 px-3 py-2 text-left text-xs transition-colors hover:bg-elevated ${o.value === value ? 'text-emerald' : 'text-txt-primary'} ${mono ? 'font-mono' : ''}`}>
            <span>{o.label}</span>
            {o.value === value && <Check className="h-3.5 w-3.5" strokeWidth={1.75} />}
          </button>
        ))}
      </div>
    </Popover>
  );
}
