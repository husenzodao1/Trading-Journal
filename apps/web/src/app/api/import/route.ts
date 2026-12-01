/** POST /api/import — воридкунии JSON (савдоҳои такрорӣ аз рӯи broker_ticket рад мешаванд) */
import { z } from 'zod';
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { buildTradeRow } from '@/lib/trades';
import { TradeCreateSchema } from '@tj/shared';

export const maxDuration = 60;
const Schema = z.object({ trades: z.array(z.record(z.unknown())).max(5000), taxonomies: z.array(z.object({ type: z.enum(['tag', 'mood', 'rule']), label: z.string().max(60) })).optional() });

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const body = await parseBody(req, Schema);
  let imported = 0, failed = 0;
  const rows = [];
  for (const raw of body.trades) {
    const p = TradeCreateSchema.safeParse({ ...raw, opened_at: raw.opened_at ? new Date(String(raw.opened_at)).toISOString() : undefined, closed_at: raw.closed_at ? new Date(String(raw.closed_at)).toISOString() : null, screenshot_paths: [] });
    if (!p.success) { failed++; continue; }
    try {
      rows.push(await buildTradeRow(user.id, p.data, { source: 'import', broker_ticket: `import:${String(raw.id ?? `${p.data.pair}-${p.data.opened_at}`)}` }));
    } catch { failed++; }
  }
  for (let i = 0; i < rows.length; i += 200) {
    const { data, error } = await sb.from('trades').upsert(rows.slice(i, i + 200), { onConflict: 'user_id,broker_ticket', ignoreDuplicates: true }).select('id');
    if (error) throw error;
    imported += data?.length ?? 0;
  }
  if (body.taxonomies?.length) {
    await sb.from('user_taxonomies').upsert(body.taxonomies.map((t) => ({ ...t, user_id: user.id, sort_order: 100 })), { onConflict: 'user_id,type,label', ignoreDuplicates: true });
  }
  return ok({ imported, failed, skipped: rows.length - imported });
});
