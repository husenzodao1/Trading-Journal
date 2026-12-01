'use client';
/** Навигатсияи поён: танҳо 4 нишона, бе матн; хати 2px бо ҳаракати пружинӣ */
import { t } from '@/lib/i18n';
import { useLayoutEffect, useRef, useState } from 'react';
import { CandlestickChart, BarChart2, Calendar, Sparkles } from 'lucide-react';
import { useApp, type View } from '@/store/app';
import { track } from '@/lib/client/telemetry';

const ITEMS: Array<{ v: View; Icon: typeof Sparkles; label: string }> = [
  { v: 'journal', Icon: CandlestickChart, label: t("График") },
  { v: 'dashboard', Icon: BarChart2, label: t("Дашборд") },
  { v: 'calendar', Icon: Calendar, label: t("Тақвим") },
  { v: 'ai', Icon: Sparkles, label: 'AI' },
];

export function BottomNav() {
  const view = useApp((s) => s.view);
  const setView = useApp((s) => s.setView);
  const refs = useRef<Record<string, HTMLButtonElement | null>>({});
  const [ind, setInd] = useState({ x: 0, w: 0 });
  useLayoutEffect(() => {
    const upd = () => { const b = refs.current[view]; if (b) setInd({ x: b.offsetLeft, w: b.offsetWidth }); };
    upd();
    window.addEventListener('resize', upd);
    return () => window.removeEventListener('resize', upd);
  }, [view]);
  return (
    <nav className="fixed bottom-0 left-0 right-0 z-40 flex h-14 items-center justify-center border-t border-hairline bg-canvas px-4 pb-[env(safe-area-inset-bottom)]">
      <div className="relative grid h-full w-full max-w-md grid-cols-4">
        {ITEMS.map(({ v, Icon, label }) => (
          <button key={v} ref={(el) => { refs.current[v] = el; }} type="button" aria-label={label} title={label}
            onClick={() => { setView(v); track('view_switch', { metadata: { view: v } }); }}
            className={`flex h-full items-center justify-center transition-all active:scale-90 ${view === v ? 'text-emerald' : 'text-[#6B7280] hover:text-txt-primary'}`}>
            <Icon className="h-[21px] w-[21px]" strokeWidth={1.5} />
          </button>
        ))}
        <span className="pointer-events-none absolute left-0 top-0 h-[2px] bg-emerald"
          style={{ width: ind.w, transform: `translateX(${ind.x}px)`, transition: 'transform 380ms cubic-bezier(0.34,1.36,0.64,1), width 380ms cubic-bezier(0.34,1.36,0.64,1)' }} />
      </div>
    </nav>
  );
}
