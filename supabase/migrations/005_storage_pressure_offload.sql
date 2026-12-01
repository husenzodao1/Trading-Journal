-- =====================================================================
-- 005_storage_pressure_offload.sql
-- Ҳифзи Supabase аз пуршавӣ.
-- Ғоя: то вақте ки база хеле пур нашудааст, ҳеҷ чиз ба телефон гузаронида
-- намешавад. Вақте ки ҳаҷм ба ҳадди «нарм» (80%) мерасад, аввал кэши
-- шамъҳои ба савдо вобастанабуда, телеметрияи кӯҳна ва чартҳои дохили
-- паёмҳои AI-и кӯҳна тоза мешаванд (онҳоро дубора аз манбаъ гирифтан мумкин).
-- Вақте ки ба ҳадди «сахт» (85%) мерасад, савдоҳои хеле кӯҳна бо
-- чарт ва скриншотҳояшон ба телефон (Room) интиқол меёбанд ва дар база
-- танҳо хулосаи хурд (offloaded_trades) мемонад, то омор ва баланс дуруст бошад.
-- =====================================================================
create table if not exists public.app_config (
  key   text primary key,
  value jsonb not null
);
alter table public.app_config enable row level security;
drop policy if exists app_config_read on public.app_config;
create policy app_config_read on public.app_config for select to authenticated using (true);

insert into public.app_config (key, value) values
  ('db_size_limit_mb', '500'::jsonb),
  ('soft_threshold',   '0.80'::jsonb),
  ('hard_threshold',   '0.85'::jsonb),
  ('target_ratio',     '0.70'::jsonb),
  ('min_offload_age_days', '90'::jsonb)
on conflict (key) do nothing;

-- Хулосаи сабуки савдоҳое, ки ба телефон интиқол ёфтаанд
create table if not exists public.offloaded_trades (
  trade_id         uuid primary key,
  user_id          uuid not null references auth.users(id) on delete cascade,
  pair             text not null,
  direction        text not null,
  entry_price      numeric(20,8),
  exit_price       numeric(20,8),
  sl               numeric(20,8),
  tp               numeric(20,8),
  lot              numeric(14,4),
  pnl              numeric(16,2) not null,
  rr               numeric(8,2)  not null default 0,
  session          text,
  mood             text,
  tags             text[] not null default '{}',
  discipline_score int not null default 0,
  opened_at        timestamptz not null,
  closed_at        timestamptz,
  checksum         text not null,
  device_label     text,
  offloaded_at     timestamptz not null default now()
);
create index if not exists offloaded_user_idx on public.offloaded_trades (user_id, opened_at desc);
alter table public.offloaded_trades enable row level security;
drop policy if exists offloaded_own_read on public.offloaded_trades;
create policy offloaded_own_read on public.offloaded_trades for select to authenticated using (auth.uid() = user_id);
drop policy if exists offloaded_own_insert on public.offloaded_trades;
create policy offloaded_own_insert on public.offloaded_trades for insert to authenticated with check (auth.uid() = user_id);

-- Ҳолати истифодаи ҷой (барои ҳама корбарон хондани он бехатар аст)
create or replace function public.storage_status() returns jsonb
language plpgsql stable security definer set search_path = public, storage as $$
declare
  db_bytes bigint := pg_database_size(current_database());
  media_bytes bigint := 0;
  limit_mb numeric;
  soft numeric; hard numeric; target numeric;
  ratio numeric;
begin
  select coalesce(sum((metadata->>'size')::bigint), 0) into media_bytes
    from storage.objects where bucket_id = 'trade-media';
  select (value)::text::numeric into limit_mb from public.app_config where key = 'db_size_limit_mb';
  select (value)::text::numeric into soft from public.app_config where key = 'soft_threshold';
  select (value)::text::numeric into hard from public.app_config where key = 'hard_threshold';
  select (value)::text::numeric into target from public.app_config where key = 'target_ratio';
  ratio := db_bytes / (coalesce(limit_mb, 500) * 1024 * 1024);
  return jsonb_build_object(
    'db_bytes', db_bytes, 'media_bytes', media_bytes,
    'limit_bytes', (coalesce(limit_mb,500) * 1024 * 1024)::bigint,
    'ratio', round(ratio, 4), 'soft', soft, 'hard', hard, 'target', target,
    'level', case when ratio >= hard then 'hard' when ratio >= soft then 'soft' else 'ok' end
  );
end $$;
grant execute on function public.storage_status() to authenticated;

-- Марҳилаи 1 (нарм): тоза кардани маълумоти дубора ба даст овардашаванда (танҳо service_role)
create or replace function public.prune_regenerable_data(p_max_rows int default 50000) returns jsonb
language plpgsql security definer set search_path = public as $$
declare c_candles int := 0; c_logs int := 0; c_blocks int := 0;
begin
  -- шамъҳое, ки ба ягон савдои зинда (±3 рӯз) вобаста нестанд, аз кӯҳнатарин
  with victims as (
    select c.ctid from public.candles_cache c
     where not exists (
       select 1 from public.trades t
        where t.pair = c.symbol
          and to_timestamp(c.ts) between t.opened_at - interval '3 days' and coalesce(t.closed_at, t.opened_at) + interval '3 days')
       and c.fetched_at < now() - interval '1 day'
     order by c.fetched_at asc
     limit p_max_rows)
  delete from public.candles_cache c using victims v where c.ctid = v.ctid;
  get diagnostics c_candles = row_count;

  delete from public.user_activity_logs where created_at < now() - interval '180 days';
  get diagnostics c_logs = row_count;

  -- чартҳои дохили паёмҳои AI-и кӯҳна: шамъҳо хориҷ, trade_id мемонад (дубора бор мешавад)
  update public.ai_messages m
     set ui_blocks = (
       select coalesce(jsonb_agg(case when b->>'type' = 'inline_chart'
                                      then b - 'candles' || jsonb_build_object('candles_pruned', true)
                                      else b end), '[]'::jsonb)
         from jsonb_array_elements(m.ui_blocks) b)
   where m.created_at < now() - interval '60 days'
     and m.ui_blocks @> '[{"type":"inline_chart"}]';
  get diagnostics c_blocks = row_count;

  return jsonb_build_object('candles', c_candles, 'logs', c_logs, 'ai_blocks', c_blocks);
end $$;
revoke all on function public.prune_regenerable_data(int) from public, anon, authenticated;

-- Марҳилаи 2 (сахт): номзадҳо барои интиқол ба телефон (кӯҳнатаринҳо аввал)
create or replace function public.offload_candidates(p_limit int default 200) returns setof uuid
language sql stable security invoker set search_path = public as $$
  select t.id from public.trades t
   where t.user_id = auth.uid()
     and t.status = 'CLOSED'
     and t.opened_at < now() - make_interval(days => (select (value)::text::int from public.app_config where key = 'min_offload_age_days'))
   order by t.opened_at asc
   limit greatest(1, least(p_limit, 500));
$$;
grant execute on function public.offload_candidates(int) to authenticated;

-- Тасдиқи интиқол: телефон checksum-ро бозмегардонад → дар база хулоса мемонад, савдо нест мешавад.
-- Танҳо вақте иҷозат дода мешавад, ки база дар ҳолати «сахт» бошад.
create or replace function public.confirm_offload(p_ids uuid[], p_checksums text[], p_device text default null)
returns int language plpgsql security invoker set search_path = public as $$
declare st jsonb := public.storage_status(); n int := 0;
begin
  if st->>'level' <> 'hard' then
    raise exception 'Ҷои база кофист — интиқол лозим нест' using errcode = 'P0001';
  end if;
  if coalesce(array_length(p_ids,1),0) <> coalesce(array_length(p_checksums,1),0) then
    raise exception 'checksum mismatch' using errcode = '22023';
  end if;

  insert into public.offloaded_trades (trade_id, user_id, pair, direction, entry_price, exit_price, sl, tp, lot,
                                       pnl, rr, session, mood, tags, discipline_score, opened_at, closed_at, checksum, device_label)
  select t.id, t.user_id, t.pair, t.direction, t.entry_price, t.exit_price, t.sl, t.tp, t.lot,
         t.pnl, t.rr, t.session, t.mood, t.tags, t.discipline_score, t.opened_at, t.closed_at, x.cs, p_device
    from unnest(p_ids, p_checksums) as x(id, cs)
    join public.trades t on t.id = x.id and t.user_id = auth.uid()
  on conflict (trade_id) do nothing;

  perform set_config('app.trade_bypass', 'offload', true);
  delete from public.trades t
   where t.user_id = auth.uid() and t.id = any(p_ids)
     and exists (select 1 from public.offloaded_trades o where o.trade_id = t.id);
  get diagnostics n = row_count;
  perform set_config('app.trade_bypass', '', true);
  return n;
end $$;
grant execute on function public.confirm_offload(uuid[],text[],text) to authenticated;
