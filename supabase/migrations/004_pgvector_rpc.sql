-- =====================================================================
-- 004_pgvector_rpc.sql
-- Ҷустуҷӯи векторӣ: савдоҳои монанд аз рӯи шакли шамъҳо (64 хусусият)
-- ва ҷустуҷӯи маъноии заметкаҳо (embedding 1536).
-- Функсияҳо бо ҳуқуқи даъваткунанда (RLS) кор мекунанд: танҳо auth.uid().
-- =====================================================================
create or replace function public.match_similar_trades(
  p_vector vector(64), p_pair text default null, p_exclude uuid default null, p_limit int default 15
) returns table (
  id uuid, pair text, direction text, timeframe text, entry_price numeric, exit_price numeric,
  sl numeric, tp numeric, pnl numeric, rr numeric, opened_at timestamptz, session text,
  mood text, tags text[], note text, cosine double precision
) language sql stable security invoker set search_path = public as $$
  select t.id, t.pair, t.direction, t.timeframe, t.entry_price, t.exit_price, t.sl, t.tp, t.pnl, t.rr,
         t.opened_at, t.session, t.mood, t.tags, t.note,
         1 - (t.candle_vector <=> p_vector) as cosine
    from public.trades t
   where t.user_id = auth.uid()
     and t.candle_vector is not null
     and (p_pair is null or t.pair = p_pair)
     and (p_exclude is null or t.id <> p_exclude)
   order by t.candle_vector <=> p_vector
   limit greatest(1, least(p_limit, 50));
$$;

create or replace function public.search_trade_notes_semantic(
  p_embedding vector(1536), p_pair text default null, p_limit int default 10
) returns table (id uuid, pair text, direction text, opened_at timestamptz, pnl numeric, rr numeric,
                 mood text, tags text[], note text, similarity double precision)
language sql stable security invoker set search_path = public as $$
  select t.id, t.pair, t.direction, t.opened_at, t.pnl, t.rr, t.mood, t.tags, t.note,
         1 - (t.note_embedding <=> p_embedding) as similarity
    from public.trades t
   where t.user_id = auth.uid()
     and t.note_embedding is not null
     and (p_pair is null or t.pair = p_pair)
   order by t.note_embedding <=> p_embedding
   limit greatest(1, least(p_limit, 50));
$$;

grant execute on function public.match_similar_trades(vector,text,uuid,int) to authenticated;
grant execute on function public.search_trade_notes_semantic(vector,text,int) to authenticated;
