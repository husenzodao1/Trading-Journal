'use client';
import { t } from '@/lib/i18n';
import { useEffect, type ReactNode } from 'react';
import { X } from 'lucide-react';
import { useApp } from '@/store/app';
import { useCountUp } from '@/hooks/useCountUp';

/** Рақами шумориш бо EaseOutExpo */
export function CountUp({ value, format, duration = 800, className = '' }: { value: number; format: (v: number) => string; duration?: number; className?: string }) {
  const v = useCountUp(value, duration);
  return <span className={`num ${className}`}>{format(v)}</span>;
}

/** Нишонаи тугмаи паҳлӯ: хати дохилӣ ҳамвор ҳаракат мекунад */
export function SidebarIcon({ open }: { open: boolean }) {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" className={open ? 'sidebar-open' : ''} aria-hidden>
      <rect width="18" height="18" x="3" y="3" rx="2.5" />
      <line className="sidebar-line" x1="7" y1="3" x2="7" y2="21" />
    </svg>
  );
}

export function Toast() {
  const toast = useApp((s) => s.toast);
  const set = useApp((s) => s.set);
  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => set({ toast: null }), 2000);
    return () => clearTimeout(t);
  }, [toast, set]);
  if (!toast) return null;
  return (
    <div role="status" key={toast.id} className="animate-pop fixed bottom-[72px] left-1/2 z-[95] flex -translate-x-1/2 items-center gap-2 whitespace-nowrap rounded-ctl border border-hairline bg-surface px-4 py-2 text-xs text-txt-primary">
      <span className={`h-1.5 w-1.5 shrink-0 rounded-full ${toast.tone === 'err' ? 'bg-danger' : 'bg-emerald'}`} />
      <span>{toast.msg}</span>
    </div>
  );
}

export function Modal({ open, onClose, title, badge, children, width = 'max-w-md', z = 'z-[70]' }: { open: boolean; onClose: () => void; title: string; badge?: ReactNode; children: ReactNode; width?: string; z?: string }) {
  useEffect(() => {
    if (!open) return;
    const k = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose(); };
    document.addEventListener('keydown', k);
    return () => document.removeEventListener('keydown', k);
  }, [open, onClose]);
  if (!open) return null;
  return (
    <div className={`fixed inset-0 ${z} flex items-center justify-center overflow-y-auto bg-canvas/85 p-4`} onPointerDown={(e) => { if (e.target === e.currentTarget) onClose(); }} data-no-drawer-swipe>
      <div role="dialog" aria-modal aria-label={title} className={`animate-pop my-auto w-full ${width} overflow-hidden rounded-card border border-hairline bg-surface`}>
        <div className="flex items-center justify-between border-b border-hairline px-5 py-3.5">
          <div className="flex items-center gap-2.5">
            <span className="text-xs font-semibold text-txt-primary">{title}</span>
            {badge}
          </div>
          <button type="button" onClick={onClose} aria-label={t("Пӯшидан")} className="p-1 text-txt-secondary transition-colors hover:text-txt-primary">
            <X className="h-4 w-4" strokeWidth={1.5} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function Lightbox() {
  const src = useApp((s) => s.lightbox);
  const set = useApp((s) => s.set);
  if (!src) return null;
  return (
    <div className="fixed inset-0 z-[90] flex items-center justify-center bg-canvas/95 p-4" onClick={() => set({ lightbox: null })} data-no-drawer-swipe>
      <button type="button" aria-label={t("Пӯшидан")} className="fixed right-4 top-4 z-10 p-2 text-txt-secondary hover:text-txt-primary"><X className="h-6 w-6" strokeWidth={1.5} /></button>
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src={src} alt={t("Скриншот")} onClick={(e) => e.stopPropagation()} className="animate-pop max-h-[88dvh] max-w-full rounded-card border border-hairline object-contain" />
    </div>
  );
}

export function Skeleton({ className = '' }: { className?: string }) {
  return <div className={`animate-pulse rounded-ctl bg-elevated/60 ${className}`} />;
}
