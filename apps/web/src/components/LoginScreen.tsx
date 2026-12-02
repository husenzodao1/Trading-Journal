'use client';
/** Sign-in: endless cinematic market + «Trade Atlas» + minimal green «Continue with Google» */
import { useEffect, useRef, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { signInWithGoogle } from '@/lib/client/auth';
import { t } from '@/lib/i18n';

type Bar = { o: number; h: number; l: number; c: number };

function useMarket(ref: React.RefObject<HTMLCanvasElement | null>) {
  useEffect(() => {
    const cv = ref.current; if (!cv) return;
    const ctx = cv.getContext('2d')!;
    const g = () => { let u = 0, v = 0; while (!u) u = Math.random(); while (!v) v = Math.random(); return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * v); };
    const bars: Bar[] = []; let p = 100;
    for (let i = 0; i < 90; i++) { const b = { o: p, h: p, l: p, c: p }; for (let k = 0; k < 6; k++) { p += g() * 0.35; b.h = Math.max(b.h, p); b.l = Math.min(b.l, p); } b.c = p; bars.push(b); }
    let vol = 1, drift = 0, acc = 0, last = 0, lo = Math.min(...bars.map((b) => b.l)), hi = Math.max(...bars.map((b) => b.h)), raf = 0;
    const PERIOD = 1400;
    const frame = (ts: number) => {
      const dt = Math.min(64, last ? ts - last : 16); last = ts; acc += dt;
      const b = bars[bars.length - 1]!;
      b.c += (g() * 0.06 * vol + drift * 0.012) * Math.sqrt(dt / 16); b.h = Math.max(b.h, b.c); b.l = Math.min(b.l, b.c);
      if (acc >= PERIOD) {
        acc -= PERIOD; vol = Math.min(3, Math.max(0.4, vol * 0.92 + 0.08 * (0.6 + Math.abs(g()) * 1.4)));
        if (Math.random() < 0.08) drift = g() * 0.9; drift *= 0.97;
        bars.push({ o: b.c, h: b.c, l: b.c, c: b.c }); if (bars.length > 160) bars.shift();
      }
      const vis = bars.slice(-70); const k = 1 - Math.exp(-dt / 900);
      lo += (Math.min(...vis.map((x) => x.l)) - lo) * k; hi += (Math.max(...vis.map((x) => x.h)) - hi) * k;
      const dpr = window.devicePixelRatio || 1, W = cv.clientWidth, H = cv.clientHeight;
      if (cv.width !== W * dpr) { cv.width = W * dpr; cv.height = H * dpr; }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0); ctx.clearRect(0, 0, W, H);
      const n = W < 700 ? 60 : 110, bw = W / n, top = H * 0.3, bot = H * 0.8, span = Math.max(hi - lo, 1e-6) * 1.15, mid = (hi + lo) / 2;
      const y = (v: number) => bot - ((v - (mid - span / 2)) / span) * (bot - top);
      ctx.strokeStyle = '#151920'; ctx.lineWidth = 1;
      for (let i = 0; i <= 6; i++) { const yy = top + ((bot - top) * i) / 6; ctx.beginPath(); ctx.moveTo(0, yy); ctx.lineTo(W, yy); ctx.stroke(); }
      const shift = (acc / PERIOD) * bw; const list = bars.slice(-(n + 2));
      list.forEach((x, i) => {
        const cx = W - (list.length - 1 - i) * bw - bw * 0.5 - shift + bw; if (cx < -bw || cx > W + bw) return;
        const a = 0.25 + 0.75 * Math.min(1, Math.max(0, Math.min(cx, W - cx) / (W * 0.18)));
        const col = x.c >= x.o ? `rgba(62,207,142,${a})` : `rgba(224,90,90,${a})`;
        ctx.strokeStyle = col; ctx.fillStyle = col; ctx.lineWidth = Math.max(1, bw * 0.08);
        ctx.beginPath(); ctx.moveTo(cx, y(x.h)); ctx.lineTo(cx, y(x.l)); ctx.stroke();
        const t1 = y(Math.max(x.o, x.c)), b1 = y(Math.min(x.o, x.c)); ctx.fillRect(cx - bw * 0.3, t1, bw * 0.6, Math.max(1.5, b1 - t1));
      });
      const ly = y(bars[bars.length - 1]!.c);
      ctx.setLineDash([3, 7]); ctx.strokeStyle = 'rgba(62,207,142,.35)'; ctx.beginPath(); ctx.moveTo(0, ly); ctx.lineTo(W, ly); ctx.stroke(); ctx.setLineDash([]);
      ctx.fillStyle = '#3ECF8E'; ctx.beginPath(); ctx.arc(W - bw * 0.5, ly, 3.2, 0, Math.PI * 2); ctx.fill();
      const g1 = ctx.createLinearGradient(0, 0, 0, top + 40); g1.addColorStop(0, '#0D0F13'); g1.addColorStop(1, 'rgba(13,15,19,0)'); ctx.fillStyle = g1; ctx.fillRect(0, 0, W, top + 40);
      const g2 = ctx.createLinearGradient(0, bot - 30, 0, H * 0.92); g2.addColorStop(0, 'rgba(13,15,19,0)'); g2.addColorStop(1, '#0D0F13'); ctx.fillStyle = g2; ctx.fillRect(0, bot - 30, W, H);
      raf = requestAnimationFrame(frame);
    };
    raf = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(raf);
  }, [ref]);
}

export function LoginScreen() {
  const ref = useRef<HTMLCanvasElement>(null);
  const [busy, setBusy] = useState(false);
  useMarket(ref);
  return (
    <div className="relative h-[100dvh] w-full overflow-hidden bg-canvas">
      <canvas ref={ref} className="absolute inset-0 h-full w-full animate-[fadein_1.4s_ease-out]" />
      <div className="absolute inset-x-0 top-[9vh] flex flex-col items-center">
        <h1 className="font-display text-[52px] leading-none tracking-tight text-txt-primary">Trade <em className="text-emerald">Atlas</em></h1>
        <p className="mt-3 font-mono text-[10px] tracking-[0.3em] text-txt-secondary">{t('ЖУРНАЛ ТРЕЙДЕРА · AI-АНАЛИТИК')}</p>
      </div>
      <div className="absolute inset-x-0 bottom-0 mx-auto flex max-w-sm flex-col items-center px-6 pb-[max(28px,env(safe-area-inset-bottom))]">
        <button type="button" disabled={busy} onClick={() => { setBusy(true); void signInWithGoogle(); }}
          className="flex h-[52px] w-full items-center justify-center gap-3 rounded-[14px] bg-emerald text-[15px] font-semibold text-canvas transition hover:bg-emerald-hover disabled:opacity-80">
          {busy ? <Loader2 className="h-5 w-5 animate-spin" /> : (
            <span className="flex h-5 w-5 items-center justify-center rounded-full bg-white">
              <svg viewBox="0 0 48 48" className="h-3.5 w-3.5"><path fill="#EA4335" d="M24 9.5c3.5 0 6.6 1.2 9 3.6l6.7-6.7C35.6 2.4 30.2 0 24 0 14.6 0 6.6 5.4 2.7 13.3l7.8 6C12.4 13.7 17.7 9.5 24 9.5z"/><path fill="#4285F4" d="M46.1 24.6c0-1.6-.1-3.1-.4-4.6H24v9h12.4c-.5 2.9-2.2 5.3-4.6 6.9l7.4 5.7c4.3-4 6.9-9.9 6.9-17z"/><path fill="#FBBC05" d="M10.5 28.7A14.6 14.6 0 0 1 9.5 24c0-1.6.3-3.2.8-4.7l-7.8-6A24 24 0 0 0 0 24c0 3.9.9 7.5 2.6 10.7l7.9-6z"/><path fill="#34A853" d="M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.4-5.7c-2.1 1.4-4.8 2.3-8.5 2.3-6.3 0-11.6-4.2-13.5-9.9l-7.9 6C6.6 42.6 14.6 48 24 48z"/></svg>
            </span>
          )}
          {t('Войти через Google')}
        </button>
        <p className="mt-3 text-[10px] text-txt-muted">{t('Только для владельца журнала')}</p>
      </div>
    </div>
  );
}
