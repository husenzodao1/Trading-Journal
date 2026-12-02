/**
 * Interface languages: Russian (default) and English.
 * Keys are source texts (legacy Tajik or Russian): RU = i18n.ru.ts, EN = i18n/ru-en.json (from the Russian text).
 * Params: t('Барои {pair} сабт нест', { pair }).
 */
import { RU } from './i18n.ru';
import { setMonthNamesShort } from '@tj/shared';
import RU_EN from '../../../../i18n/ru-en.json';

const EN = RU_EN as Record<string, string>;
export type Lang = 'ru' | 'en';
const KEY = 'tj-lang';
let current: Lang = 'ru';
if (typeof window !== 'undefined') {
  try { const v = localStorage.getItem(KEY); if (v === 'ru' || v === 'en') current = v; } catch { /* */ }
}

export const getLang = (): Lang => current;
export function setLang(l: Lang) {
  try { localStorage.setItem(KEY, l); } catch { /* */ }
  current = l;
  if (typeof window !== 'undefined') location.reload();
}

export function t(s: string, params?: Record<string, string | number>): string {
  const ru = RU[s] ?? s;
  let out = current === 'en' ? EN[ru] ?? ru : ru;
  if (params) for (const [k, v] of Object.entries(params)) out = out.split(`{${k}}`).join(String(v));
  return out;
}

const MONTHS = {
  en: ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'],
  ru: ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь', 'Июль', 'Август', 'Сентябрь', 'Октябрь', 'Ноябрь', 'Декабрь'],
};
const MONTHS_SHORT = {
  en: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'],
  ru: ['Янв', 'Фев', 'Мар', 'Апр', 'Май', 'Июн', 'Июл', 'Авг', 'Сен', 'Окт', 'Ноя', 'Дек'],
};
const WD_SHORT = { en: ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'], ru: ['Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб', 'Вс'] };
const WD_MINI = { en: ['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'], ru: ['Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб', 'Вс'] };
setMonthNamesShort(MONTHS_SHORT[current]);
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
