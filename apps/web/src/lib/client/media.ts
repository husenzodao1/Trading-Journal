'use client';
/**
 * Скриншотҳо: пеш аз боркунӣ ба WEBP (≤ 1600px) фишурда мешаванд — ин ҷои Supabase-ро сарфа мекунад.
 * Сабадаи хусусӣ `trade-media`, роҳ: <userId>/<tradeId|new>/<uuid>.webp
 */
import { sb } from './supabase';

export async function compressImage(file: File, maxSide = 1600, quality = 0.82): Promise<Blob> {
  if (!file.type.startsWith('image/')) throw new Error('Танҳо тасвир');
  const bmp = await createImageBitmap(file);
  const scale = Math.min(1, maxSide / Math.max(bmp.width, bmp.height));
  const w = Math.round(bmp.width * scale), h = Math.round(bmp.height * scale);
  const canvas = document.createElement('canvas');
  canvas.width = w; canvas.height = h;
  canvas.getContext('2d')!.drawImage(bmp, 0, 0, w, h);
  bmp.close();
  const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/webp', quality));
  if (!blob) throw new Error('Фишурдан иҷро нашуд');
  return blob;
}

export async function uploadScreenshot(userId: string, tradeId: string | null, file: File): Promise<string> {
  const blob = await compressImage(file);
  if (blob.size > 5 * 1024 * 1024) throw new Error('Файл аз 5MB калон аст');
  const path = `${userId}/${tradeId ?? 'new'}/${crypto.randomUUID()}.webp`;
  const { error } = await sb().storage.from('trade-media').upload(path, blob, { contentType: 'image/webp', upsert: false });
  if (error) throw new Error('Боркунии расм иҷро нашуд');
  return path;
}

const signed = new Map<string, { url: string; exp: number }>();
export async function signedUrls(paths: string[]): Promise<Record<string, string>> {
  const now = Date.now();
  const need = paths.filter((p) => !signed.has(p) || signed.get(p)!.exp < now);
  if (need.length) {
    const { data } = await sb().storage.from('trade-media').createSignedUrls(need, 3600);
    for (const d of data ?? []) if (d.path && d.signedUrl) signed.set(d.path, { url: d.signedUrl, exp: now + 3500_000 });
  }
  return Object.fromEntries(paths.filter((p) => signed.has(p)).map((p) => [p, signed.get(p)!.url]));
}

export async function fileToDataUrl(file: File | Blob): Promise<string> {
  return new Promise((res, rej) => { const r = new FileReader(); r.onload = () => res(String(r.result)); r.onerror = rej; r.readAsDataURL(file); });
}
