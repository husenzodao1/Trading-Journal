'use client';
/**
 * Рендерери бехатари Markdown барои ҷавобҳои AI (бе dangerouslySetInnerHTML):
 * сарлавҳаҳо, **ғафс**, *курсив*, `код`, ~~хат~~, рӯйхатҳо, қадамҳои рақамдор,
 * ҷадвалҳо, иқтибос, блоки код ва хати ҷудокунанда. Матни нопурра (streaming) низ дуруст намоиш дода мешавад.
 */
import { Fragment, memo, type ReactNode } from 'react';

type Block =
  | { k: 'h'; level: number; text: string }
  | { k: 'p'; text: string }
  | { k: 'ul'; items: string[] }
  | { k: 'ol'; items: string[]; start: number }
  | { k: 'quote'; text: string }
  | { k: 'code'; text: string }
  | { k: 'table'; head: string[]; rows: string[][]; align: Array<'left' | 'right' | 'center'> }
  | { k: 'hr' };

const isTableSep = (l: string) => /^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$/.test(l);
const cells = (l: string) => l.trim().replace(/^\|/, '').replace(/\|$/, '').split('|').map((c) => c.trim());

export function parseBlocks(src: string): Block[] {
  const lines = src.replace(/\r/g, '').split('\n');
  const out: Block[] = [];
  let i = 0;
  while (i < lines.length) {
    const line = lines[i]!;
    if (!line.trim()) { i++; continue; }
    if (/^```/.test(line.trim())) {
      const buf: string[] = []; i++;
      while (i < lines.length && !/^```/.test(lines[i]!.trim())) buf.push(lines[i++]!);
      i++; out.push({ k: 'code', text: buf.join('\n') }); continue;
    }
    const h = /^(#{1,6})\s+(.*)$/.exec(line);
    if (h) { out.push({ k: 'h', level: h[1]!.length, text: h[2]!.replace(/\s*#+\s*$/, '') }); i++; continue; }
    if (/^\s*([-*_])(\s*\1){2,}\s*$/.test(line)) { out.push({ k: 'hr' }); i++; continue; }
    if (line.includes('|') && i + 1 < lines.length && isTableSep(lines[i + 1]!)) {
      const head = cells(line);
      const align = cells(lines[i + 1]!).map((c) => (c.startsWith(':') && c.endsWith(':') ? 'center' : c.endsWith(':') ? 'right' : 'left') as 'left' | 'right' | 'center');
      i += 2;
      const rows: string[][] = [];
      while (i < lines.length && lines[i]!.includes('|') && lines[i]!.trim()) rows.push(cells(lines[i++]!));
      out.push({ k: 'table', head, rows, align }); continue;
    }
    if (/^\s*>/.test(line)) {
      const buf: string[] = [];
      while (i < lines.length && /^\s*>/.test(lines[i]!)) buf.push(lines[i++]!.replace(/^\s*>\s?/, ''));
      out.push({ k: 'quote', text: buf.join('\n') }); continue;
    }
    if (/^\s*[-*•]\s+/.test(line)) {
      const items: string[] = [];
      while (i < lines.length && (/^\s*[-*•]\s+/.test(lines[i]!) || (/^\s{2,}\S/.test(lines[i]!) && items.length))) {
        const l = lines[i++]!;
        if (/^\s*[-*•]\s+/.test(l)) items.push(l.replace(/^\s*[-*•]\s+/, '')); else items[items.length - 1] += ' ' + l.trim();
      }
      out.push({ k: 'ul', items }); continue;
    }
    const ol = /^\s*(\d+)[.)]\s+/.exec(line);
    if (ol) {
      const items: string[] = [];
      while (i < lines.length && (/^\s*\d+[.)]\s+/.test(lines[i]!) || (/^\s{2,}\S/.test(lines[i]!) && items.length))) {
        const l = lines[i++]!;
        if (/^\s*\d+[.)]\s+/.test(l)) items.push(l.replace(/^\s*\d+[.)]\s+/, '')); else items[items.length - 1] += ' ' + l.trim();
      }
      out.push({ k: 'ol', items, start: Number(ol[1]) }); continue;
    }
    const buf: string[] = [];
    while (i < lines.length && lines[i]!.trim() && !/^(#{1,6}\s|```|\s*>|\s*[-*•]\s+|\s*\d+[.)]\s+)/.test(lines[i]!) && !(lines[i]!.includes('|') && i + 1 < lines.length && isTableSep(lines[i + 1]!))) buf.push(lines[i++]!);
    out.push({ k: 'p', text: buf.join('\n') });
  }
  return out;
}

/** Inline: **ғафс**, __ғафс__, *курсив*, _курсив_, `код`, ~~хат~~ */
export function inline(text: string, key = 'i'): ReactNode[] {
  const out: ReactNode[] = [];
  const re = /(\*\*([^*]+?)\*\*|__([^_]+?)__|`([^`]+?)`|~~([^~]+?)~~|\*([^*\s][^*]*?)\*|(?<![\p{L}\d])_([^_\s][^_]*?)_(?![\p{L}\d]))/gu;
  let last = 0, m: RegExpExecArray | null, n = 0;
  while ((m = re.exec(text))) {
    if (m.index > last) out.push(text.slice(last, m.index));
    const k = `${key}-${n++}`;
    if (m[2] ?? m[3]) out.push(<strong key={k} className="font-semibold text-txt-primary">{inline(m[2] ?? m[3]!, k)}</strong>);
    else if (m[4]) out.push(<code key={k} className="num rounded-[4px] border border-hairline bg-canvas px-1 py-px font-mono text-[12.5px] text-emerald">{m[4]}</code>);
    else if (m[5]) out.push(<s key={k} className="text-txt-muted">{inline(m[5], k)}</s>);
    else out.push(<em key={k} className="italic">{inline(m[6] ?? m[7]!, k)}</em>);
    last = m.index + m[0].length;
  }
  if (last < text.length) out.push(text.slice(last));
  // Ситораҳои ҷудонашуда (ҳангоми streaming) нишон дода намешаванд
  return out.map((x) => (typeof x === 'string' ? x.replace(/\*\*(?=\S*$)/, '') : x));
}

const withBreaks = (text: string, key: string) => text.split('\n').map((l, i, a) => <Fragment key={`${key}-${i}`}>{inline(l, `${key}-${i}`)}{i < a.length - 1 && <br />}</Fragment>);

export const Markdown = memo(function Markdown({ text }: { text: string }) {
  const blocks = parseBlocks(text);
  return (
    <div className="flex flex-col gap-3 text-[15px] leading-[1.75] text-txt-primary/95">
      {blocks.map((b, bi) => {
        const k = `b${bi}`;
        switch (b.k) {
          case 'h': {
            const cls = b.level <= 1 ? 'text-[17px]' : b.level === 2 ? 'text-[16px]' : 'text-[15px]';
            return <div key={k} className={`${cls} mt-1 font-semibold leading-snug text-txt-primary`}>{inline(b.text, k)}</div>;
          }
          case 'p': return <p key={k}>{withBreaks(b.text, k)}</p>;
          case 'ul': return (
            <ul key={k} className="flex flex-col gap-1.5">
              {b.items.map((it, i) => <li key={i} className="flex gap-2.5"><span className="mt-[0.72em] h-1 w-1 shrink-0 rounded-full bg-emerald" /><span className="min-w-0 flex-1">{inline(it, `${k}-${i}`)}</span></li>)}
            </ul>
          );
          case 'ol': return (
            <ol key={k} className="flex flex-col gap-2">
              {b.items.map((it, i) => (
                <li key={i} className="flex gap-2.5">
                  <span className="num mt-[0.2em] flex h-5 min-w-5 shrink-0 items-center justify-center rounded-pill border border-hairline bg-surface px-1 font-mono text-[11px] text-emerald">{b.start + i}</span>
                  <span className="min-w-0 flex-1">{inline(it, `${k}-${i}`)}</span>
                </li>
              ))}
            </ol>
          );
          case 'quote': return <blockquote key={k} className="border-l-2 border-emerald/60 pl-3 text-txt-secondary">{withBreaks(b.text, k)}</blockquote>;
          case 'code': return <pre key={k} className="num overflow-x-auto rounded-ctl border border-hairline bg-canvas p-3 font-mono text-[12.5px] leading-relaxed text-txt-primary">{b.text}</pre>;
          case 'hr': return <div key={k} className="h-px w-full bg-hairline" />;
          case 'table': return (
            <div key={k} className="no-scrollbar overflow-x-auto rounded-ctl border border-hairline" data-h-scroll>
              <table className="w-full border-collapse text-[13px]">
                <thead><tr className="bg-surface">{b.head.map((c, i) => <th key={i} style={{ textAlign: b.align[i] ?? 'left' }} className="whitespace-nowrap border-b border-hairline px-3 py-2 font-semibold text-txt-secondary">{inline(c, `${k}-h${i}`)}</th>)}</tr></thead>
                <tbody>{b.rows.map((r, ri) => (
                  <tr key={ri} className="border-b border-hairline last:border-b-0">
                    {b.head.map((_, ci) => <td key={ci} style={{ textAlign: b.align[ci] ?? 'left' }} className="num whitespace-nowrap px-3 py-2">{inline(r[ci] ?? '', `${k}-${ri}-${ci}`)}</td>)}
                  </tr>
                ))}</tbody>
              </table>
            </div>
          );
        }
      })}
    </div>
  );
});
