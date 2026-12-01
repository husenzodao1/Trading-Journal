'use client';
/**
 * Ишораи физикии drawer: пайгирии 1:1-и ангушт + суръат.
 *  - кушодан: (v > 0.35 && dx > 25) || progress > 0.35
 *  - пӯшидан: (v < -0.35 && dx < -25) || progress < 0.65
 *  - давомнокӣ: clamp(160, 320 - |v|·100, 320) ms
 * Дар дохили чарт танҳо аз канори чапи 24px; дар рахҳои уфуқӣ танҳо вақте scrollLeft ≤ 1.
 */
import { useEffect, useRef } from 'react';

export const DRAWER_W = 280;

interface Opts {
  enabled: () => boolean;
  isOpen: () => boolean;
  setOpen: (open: boolean) => void;
  drawer: () => HTMLElement | null;
  backdrop: () => HTMLElement | null;
}

export function applyDrawer(el: HTMLElement | null, bd: HTMLElement | null, open: boolean, duration = 240) {
  if (el) { el.style.transition = `transform ${duration}ms cubic-bezier(0.22,1,0.36,1)`; el.style.transform = `translate3d(${open ? 0 : -DRAWER_W}px,0,0)`; }
  if (bd) {
    bd.style.transition = `opacity ${duration}ms ease`;
    if (open) { bd.style.display = 'block'; requestAnimationFrame(() => { bd.style.opacity = '0.65'; }); }
    else { bd.style.opacity = '0'; setTimeout(() => { if (bd.style.opacity === '0') bd.style.display = 'none'; }, duration); }
  }
}

export function useDrawerGesture(opts: Opts) {
  const o = useRef(opts);
  o.current = opts;
  useEffect(() => {
    let tracking = false, locked: 'h' | 'v' | null = null, wasOpen = false;
    let sx = 0, sy = 0, lx = 0, px = 0, lt = 0, pt = 0;

    const canStart = (t: Touch) => {
      if (o.current.isOpen()) return true;
      const target = t.target as HTMLElement;
      if (target.closest('[data-no-drawer-swipe]')) return false;
      const chart = target.closest('[data-chart-surface]');
      if (chart) return t.clientX <= 24;
      const h = target.closest('[data-h-scroll]') as HTMLElement | null;
      if (h && h.scrollLeft > 1) return false;
      return true;
    };
    const start = (e: TouchEvent) => {
      if (e.touches.length !== 1 || !o.current.enabled()) return;
      const t = e.touches[0]!;
      if (!canStart(t)) return;
      tracking = true; locked = null; wasOpen = o.current.isOpen();
      sx = lx = px = t.clientX; sy = t.clientY; lt = pt = performance.now();
    };
    const move = (e: TouchEvent) => {
      if (!tracking || e.touches.length !== 1) return;
      const t = e.touches[0]!;
      const dx = t.clientX - sx, dy = t.clientY - sy;
      const el = o.current.drawer(), bd = o.current.backdrop();
      if (!locked) {
        if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy) * 1.25) {
          if ((!wasOpen && dx < 0) || (wasOpen && dx > 0)) { tracking = false; return; }
          locked = 'h';
          if (el) el.style.transition = 'none';
          if (bd) { bd.style.transition = 'none'; bd.style.display = 'block'; }
        } else if (Math.abs(dy) > 10) { locked = 'v'; tracking = false; return; } else return;
      }
      if (e.cancelable) e.preventDefault();
      px = lx; pt = lt; lx = t.clientX; lt = performance.now();
      const tx = wasOpen ? Math.min(0, Math.max(-DRAWER_W, dx)) : Math.min(0, Math.max(-DRAWER_W, -DRAWER_W + dx));
      const progress = (tx + DRAWER_W) / DRAWER_W;
      if (el) el.style.transform = `translate3d(${tx}px,0,0)`;
      if (bd) bd.style.opacity = (progress * 0.65).toFixed(3);
    };
    const end = () => {
      if (!tracking) return;
      const wasH = locked === 'h';
      tracking = false; locked = null;
      if (!wasH) return;
      const dx = lx - sx;
      const v = (lx - px) / Math.max(1, lt - pt);
      const tx = wasOpen ? Math.min(0, Math.max(-DRAWER_W, dx)) : Math.min(0, Math.max(-DRAWER_W, -DRAWER_W + dx));
      const progress = (tx + DRAWER_W) / DRAWER_W;
      const duration = Math.round(Math.min(320, Math.max(160, 320 - Math.abs(v) * 100)));
      const open = wasOpen ? !((v < -0.35 && dx < -25) || progress < 0.65) : (v > 0.35 && dx > 25) || progress > 0.35;
      applyDrawer(o.current.drawer(), o.current.backdrop(), open, duration);
      o.current.setOpen(open);
    };
    document.addEventListener('touchstart', start, { passive: true });
    document.addEventListener('touchmove', move, { passive: false });
    document.addEventListener('touchend', end, { passive: true });
    document.addEventListener('touchcancel', end, { passive: true });
    return () => {
      document.removeEventListener('touchstart', start);
      document.removeEventListener('touchmove', move);
      document.removeEventListener('touchend', end);
      document.removeEventListener('touchcancel', end);
    };
  }, []);
}
