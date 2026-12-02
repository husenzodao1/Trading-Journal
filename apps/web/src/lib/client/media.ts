'use client';
import { authHeaders } from './auth';
/**
 * Скриншотҳо: пеш аз боркунӣ ба WEBP (≤ 1600px) фишурда мешаванд (сарфаи ҷои Supabase)
 * ва тавассути сервер (/api/media/upload) ба сабадаи хусусӣ меравад.
 */
import { api, ApiError } from './api';
import { t } from '@/lib/i18n';

export async function compressImage(file: File, maxSide = 1600, quality = 0.82): Promise<Blob> {
  if (!file.type.startsWith('image/')) throw new Error(t('Танҳо тасвир'));
  const bmp = await createImageBitmap(file);
  const scale = Math.min(1, maxSide / Math.max(bmp.width, bmp.height));
  const w = Math.round(bmp.width * scale), h = Math.round(bmp.height * scale);
  const canvas = document.createElement('canvas');
  canvas.width = w; canvas.height = h;
  canvas.getContext('2d')!.drawImage(bmp, 0, 0, w, h);
  bmp.close();
  const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/webp', quality));
  if (!blob) throw new Error(t('Фишурдан иҷро нашуд'));
  return blob;
}

export async function uploadScreenshot(tradeId: string | null, file: File): Promise<string> {
  const blob = await compressImage(file);
  if (blob.size > 5 * 1024 * 1024) throw new Error(t('Файл аз 5MB калон аст'));
  const fd = new FormData();
  fd.append('file', new File([blob], 'shot.webp', { type: 'image/webp' }));
  if (tradeId) fd.append('trade_id', tradeId);
  const res = await fetch('/api/media/upload', { method: 'POST', body: fd, headers: await authHeaders() });
  if (!res.ok) throw new ApiError(res.status, t('Боркунии расм иҷро нашуд'));
  return ((await res.json()) as { path: string }).path;
}

const signed = new Map<string, { url: string; exp: number }>();
export async function signedUrls(paths: string[]): Promise<Record<string, string>> {
  const now = Date.now();
  const need = paths.filter((p) => !signed.has(p) || signed.get(p)!.exp < now);
  if (need.length) {
    const r = await api<{ urls: Record<string, string> }>('/api/media/sign', { method: 'POST', json: { paths: need } });
    for (const [p, u] of Object.entries(r.urls)) signed.set(p, { url: u, exp: now + 3500_000 });
  }
  return Object.fromEntries(paths.filter((p) => signed.has(p)).map((p) => [p, signed.get(p)!.url]));
}

export async function fileToDataUrl(file: File | Blob): Promise<string> {
  return new Promise((res, rej) => { const r = new FileReader(); r.onload = () => res(String(r.result)); r.onerror = rej; r.readAsDataURL(file); });
}
