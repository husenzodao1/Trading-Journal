/** POST /api/storage/offload/confirm — телефон нигоҳдориро тасдиқ кард → дар база танҳо хулоса мемонад */
import { ok, parseBody, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';
import { TRADE_COLUMNS } from '@/lib/trades';
import { tradeChecksum } from '@/lib/offload';
import { OffloadConfirmSchema } from '@tj/shared';

export const preferredRegion = 'fra1';

export const POST = route(async (req: Request) => {
  const { sb, user } = await requireUser(req);
  const body = await parseBody(req, OffloadConfirmSchema);
  const { data: trades } = await sb.from('trades').select(TRADE_COLUMNS).in('id', body.items.map((i) => i.id));
  const byId = new Map((trades ?? []).map((t) => [t.id as string, t]));
  const verified = body.items.filter((i) => { const t = byId.get(i.id); return t && tradeChecksum(t) === i.checksum; });
  if (!verified.length) return ok({ offloaded: 0, rejected: body.items.length });
  const { data: n, error } = await sb.rpc('confirm_offload', { p_ids: verified.map((v) => v.id), p_checksums: verified.map((v) => v.checksum), p_device: body.device ?? null });
  if (error) throw error;
  const paths = verified.flatMap((v) => (byId.get(v.id)?.screenshot_paths as string[] | undefined) ?? []);
  if (paths.length) await sb.storage.from('trade-media').remove(paths);
  await sb.from('user_activity_logs').insert({ user_id: user.id, event_type: 'offload_to_device', metadata: { count: n, device: body.device ?? null } });
  return ok({ offloaded: n ?? 0, rejected: body.items.length - verified.length, removed_media: paths.length });
});
