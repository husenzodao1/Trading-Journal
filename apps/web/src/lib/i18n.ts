/**
 * Забонҳо: тоҷикӣ (асосӣ) ва русӣ.
 * Калиди тарҷума — худи матни тоҷикӣ; агар тарҷума набошад, матни тоҷикӣ нишон дода мешавад.
 * Параметрҳо: t('Барои {pair} сабт нест', { pair }).
 */
import { RU } from './i18n.ru';

export type Lang = 'tg' | 'ru';
const KEY = 'tj-lang';
let current: Lang = 'tg';
if (typeof window !== 'undefined') {
  try { const v = localStorage.getItem(KEY); if (v === 'ru' || v === 'tg') current = v; } catch { /* */ }
}

export const getLang = (): Lang => current;
export function setLang(l: Lang) {
  try { localStorage.setItem(KEY, l); } catch { /* */ }
  current = l;
  if (typeof window !== 'undefined') location.reload();
}

export function t(s: string, params?: Record<string, string | number>): string {
  let out = current === 'ru' ? RU[s] ?? s : s;
  if (params) for (const [k, v] of Object.entries(params)) out = out.split(`{${k}}`).join(String(v));
  return out;
}

const MONTHS = {
  tg: ['Январ', 'Феврал', 'Март', 'Апрел', 'Май', 'Июн', 'Июл', 'Август', 'Сентябр', 'Октябр', 'Ноябр', 'Декабр'],
  ru: ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь', 'Июль', 'Август', 'Сентябрь', 'Октябрь', 'Ноябрь', 'Декабрь'],
};
const MONTHS_SHORT = {
  tg: ['Янв', 'Фев', 'Мар', 'Апр', 'Май', 'Июн', 'Июл', 'Авг', 'Сен', 'Окт', 'Ноя', 'Дек'],
  ru: ['Янв', 'Фев', 'Мар', 'Апр', 'Май', 'Июн', 'Июл', 'Авг', 'Сен', 'Окт', 'Ноя', 'Дек'],
};
const WD_SHORT = { tg: ['Душ', 'Сеш', 'Чор', 'Пан', 'Ҷум', 'Шан', 'Якш'], ru: ['Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб', 'Вс'] };
const WD_MINI = { tg: ['Дш', 'Сш', 'Чш', 'Пш', 'Ҷм', 'Шн', 'Яш'], ru: ['Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб', 'Вс'] };
export const months = () => MONTHS[current];
export const monthsShort = () => MONTHS_SHORT[current];
export const weekdaysShort = () => WD_SHORT[current];
export const weekdaysMini = () => WD_MINI[current];

/** Тартиби алифбоӣ: аввал кириллӣ (А–я), баъд лотинӣ (A–Z); «#» нодида гирифта мешавад */
export function sortLabels(list: string[]): string[] {
  const key = (s: string) => s.replace(/^#/, '');
  const cyr = (s: string) => /^[Ѐ-ӿ]/.test(key(s));
  return [...list].sort((a, b) => {
    const ca = cyr(a), cb = cyr(b);
    if (ca !== cb) return ca ? -1 : 1;
    return key(a).localeCompare(key(b), ca ? 'ru' : 'en', { sensitivity: 'base' });
  });
}
