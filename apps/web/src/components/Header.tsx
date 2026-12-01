'use client';
/** Сарлавҳа: БЕ логотип ва ном — танҳо тугмаи паҳлӯ, интихобгари асбоб, танзимот ва «+» */
import { t } from '@/lib/i18n';
import { Plus, Settings } from 'lucide-react';
import { useApp } from '@/store/app';
import { useIsDesktop } from '@/hooks/useMediaQuery';
import { InstrumentSelector } from './InstrumentSelector';
import { SidebarIcon } from './ui/misc';

export function Header() {
  const { drawerOpen, desktopDrawer, set } = useApp();
  const desktop = useIsDesktop();
  const open = desktop ? desktopDrawer : drawerOpen;
  return (
    <header className="z-40 flex h-12 shrink-0 items-center justify-between border-b border-hairline bg-surface px-3 sm:px-4">
      <div className="flex items-center gap-3">
        <button type="button" aria-label={t("Меню")} title={t("Меню")} onClick={() => set(desktop ? { desktopDrawer: !desktopDrawer } : { drawerOpen: !drawerOpen })}
          className="p-1 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90">
          <SidebarIcon open={open} />
        </button>
        <InstrumentSelector />
      </div>
      <div className="flex items-center gap-3">
        <button type="button" aria-label={t("Танзимот")} title={t("Танзимот")} onClick={() => set({ settingsOpen: true })} className="p-1 text-txt-secondary transition-colors hover:text-txt-primary active:scale-90">
          <Settings className="h-[18px] w-[18px]" strokeWidth={1.5} />
        </button>
        <button type="button" aria-label={t("Сабти нав")} title={t("Сабти нав")} onClick={() => set({ newTradeOpen: true })}
          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-ctl bg-emerald text-canvas transition-all hover:bg-emerald-hover active:scale-90">
          <Plus className="h-4 w-4" strokeWidth={2.25} />
        </button>
      </div>
    </header>
  );
}
