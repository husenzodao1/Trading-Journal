'use client';
/**
 * Стеки қадам-ба-қадами «Бозгашт»:
 *   Lightbox → Модалҳо/Popover-ҳо → Drawer → Чарти пурраэкран → Таби пешина.
 * Дар AI-чат: 1-ум бозгашт → огоҳӣ, 2-юм дар ≤ 2000ms → баромадан.
 */
import { useEffect, useRef } from 'react';
import { useApp, type View } from '@/store/app';

export function useBackStack() {
  const lastAiBack = useRef(0);
  const viewStack = useRef<View[]>(['journal']);
  const view = useApp((s) => s.view);

  useEffect(() => {
    const st = viewStack.current;
    if (view !== 'ai' && st[st.length - 1] !== view) st.push(view);
    if (st.length > 20) st.splice(0, st.length - 20);
  }, [view]);

  useEffect(() => {
    try { history.replaceState({ tj: 'root' }, ''); history.pushState({ tj: 'guard' }, ''); } catch { /* */ }
    const guard = () => { try { history.pushState({ tj: 'guard' }, ''); } catch { /* */ } };
    const onPop = () => {
      const s = useApp.getState();
      if (s.lightbox) { s.set({ lightbox: null }); return guard(); }
      if (s.settingsOpen) { s.set({ settingsOpen: false }); return guard(); }
      if (s.newTradeOpen) { s.set({ newTradeOpen: false }); return guard(); }
      if (s.popover) { s.set({ popover: null }); return guard(); }
      if (s.similarityOpen) { s.set({ similarityOpen: false }); return guard(); }
      if (s.aiDrawerOpen) { s.set({ aiDrawerOpen: false }); return guard(); }
      if (s.drawerOpen) { s.set({ drawerOpen: false }); return guard(); }
      if (s.chartFullscreen) { s.set({ chartFullscreen: false }); return guard(); }
      if (s.view === 'ai') {
        const now = Date.now();
        if (now - lastAiBack.current < 2000) { lastAiBack.current = 0; s.setView(s.prevMainView); }
        else { lastAiBack.current = now; s.showToast('Барои баромадан бори дигар пахш кунед'); }
        return guard();
      }
      const st = viewStack.current;
      if (st.length > 1) { st.pop(); s.setView(st[st.length - 1]!); return guard(); }
      if (s.view !== 'journal') { s.setView('journal'); return guard(); }
      // Дар решаи журнал — иҷозати баромадан аз барнома
    };
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);
}
