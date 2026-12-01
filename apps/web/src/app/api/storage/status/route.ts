/** GET /api/storage/status — сатҳи пуршавии база ва шумораи номзадҳо барои интиқол ба телефон */
import { ok, route } from '@/lib/http';
import { requireUser } from '@/lib/supabase/server';

export const dynamic = 'force-dynamic';

export const GET = route(async (req: Request) => {
  const { sb } = await requireUser(req);
  const { data: status, error } = await sb.rpc('storage_status');
  if (error) throw error;
  let candidates = 0;
  if (status?.level === 'hard') {
    const { data } = await sb.rpc('offload_candidates', { p_limit: 500 });
    candidates = (data ?? []).length;
  }
  const { count } = await sb.from('offloaded_trades').select('trade_id', { count: 'exact', head: true });
  return ok({ ...status, offload_candidates: candidates, offloaded_count: count ?? 0 });
});
