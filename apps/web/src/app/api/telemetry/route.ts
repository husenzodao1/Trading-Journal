/** POST /api/telemetry — рӯйдодҳои рафтор (бастаҳо то 100) барои ошкор кардани хатогиҳо */
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TelemetrySchema } from '@tj/shared';

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const { events } = await parseBody(req, TelemetrySchema);
  const rows = events.map((e) => ({ user_id: user.id, event_type: e.event_type, pair: e.pair ?? null, trade_id: e.trade_id ?? null, metadata: e.metadata, created_at: e.created_at ?? new Date().toISOString() }));
  const { error } = await sb.from('user_activity_logs').insert(rows);
  if (error) throw error;
  return ok({ accepted: rows.length });
});
