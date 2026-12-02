/** Date / number formatting. Short month names are switchable (RU default, EN via setMonthNamesShort). */
export const MONTHS_TG = ['Январ', 'Феврал', 'Март', 'Апрел', 'Май', 'Июн', 'Июл', 'Август', 'Сентябр', 'Октябр', 'Ноябр', 'Декабр'];
export const MONTHS_SHORT_TG = ['Янв', 'Фев', 'Мар', 'Апр', 'Май', 'Июн', 'Июл', 'Авг', 'Сен', 'Окт', 'Ноя', 'Дек'];
export const WEEKDAYS_SHORT_TG = ['Душ', 'Сеш', 'Чор', 'Пан', 'Ҷум', 'Шан', 'Якш'];
export const WEEKDAYS_MINI_TG = ['Дш', 'Сш', 'Чш', 'Пш', 'Ҷм', 'Шн', 'Яш'];
let MONTH_NAMES_SHORT = ['Янв', 'Фев', 'Мар', 'Апр', 'Май', 'Июн', 'Июл', 'Авг', 'Сен', 'Окт', 'Ноя', 'Дек'];
export function setMonthNamesShort(names: string[]) { if (names.length === 12) MONTH_NAMES_SHORT = names; }

/** Қисмҳои сана дар минтақаи вақти додашуда */
export function zonedParts(d: Date | string | number, timeZone = 'Asia/Dushanbe') {
  const date = new Date(d);
  const f = new Intl.DateTimeFormat('en-GB', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false });
  const p = Object.fromEntries(f.formatToParts(date).map((x) => [x.type, x.value]));
  const hour = p.hour === '24' ? '00' : p.hour!;
  return { y: Number(p.year), m: Number(p.month), d: Number(p.day), hh: hour, mm: p.minute!, iso: `${p.year}-${p.month}-${p.day}` };
}

export function fmtDateShort(d: Date | string | number, tz?: string): string {
  const p = zonedParts(d, tz);
  return `${p.d} ${MONTH_NAMES_SHORT[p.m - 1]} ${p.y}`;
}
export function fmtDateHeader(d: Date | string | number, tz?: string): string {
  return fmtDateShort(d, tz).toUpperCase();
}
export function fmtTime(d: Date | string | number, tz?: string): string {
  const p = zonedParts(d, tz);
  return `${p.hh}:${p.mm}`;
}
export function fmtMoney(v: number, signed = false): string {
  const abs = Math.abs(v).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  if (!signed) return `${v < 0 ? '-' : ''}$${abs}`;
  return `${v >= 0 ? '+' : '-'}$${abs}`;
}
export function fmtPrice(v: number | null | undefined, decimals: number): string {
  if (v == null || !isFinite(v)) return '—';
  return v.toFixed(decimals);
}
export function fmtRR(v: number): string {
  return `${v >= 0 ? '+' : ''}${v.toFixed(2)}R`;
}
