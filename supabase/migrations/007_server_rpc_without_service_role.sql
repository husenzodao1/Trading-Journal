-- =====================================================================
-- 007_server_rpc_without_service_role.sql
-- Сервер БЕ калиди service_role кор мекунад:
--   • маълумоти ҷамъиятии бозор (каталог, кэши шамъҳо) барои хондан кушода аст;
--   • амалҳои ҳуқуқдор — танҳо тавассути функсияҳои SECURITY DEFINER, ки
--     «сирри сервер»-ро (SERVER_RPC_SECRET дар Vercel) месанҷанд.
--   • Худи сирр дар схемаи `private` аст (PostgREST онро намебинад). Қимати он
--     дар ин файл НЕСТ — онро танҳо дар база ва Vercel гузоштан лозим.
-- =====================================================================
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
create table if not exists private.app_secrets (key text primary key, value text not null);
revoke all on private.app_secrets from public, anon, authenticated;

create or replace function private.check_server(p_secret text) returns void
language plpgsql stable security definer set search_path = private, public as $$
declare v text;
begin
  select value into v from private.app_secrets where key = 'server_rpc_secret';
  if v is null or p_secret is null or length(p_secret) < 32 or v <> p_secret then
    raise exception 'forbidden' using errcode = '42501';
  end if;
end $$;
revoke all on function private.check_server(text) from public, anon, authenticated;

-- Маълумоти ҷамъиятии бозор
drop policy if exists catalog_read_anon on public.instrument_catalog;
create policy catalog_read_anon on public.instrument_catalog for select to anon using (true);
drop policy if exists candles_read_anon on public.candles_cache;
create policy candles_read_anon on public.candles_cache for select to anon using (true);

-- Каталог
create or replace function public.srv_upsert_instrument(p_secret text, p_row jsonb) returns void
language plpgsql security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  insert into public.instrument_catalog (symbol, display_name, asset_class, provider, upstream_symbol, contract_size, decimals, is_featured, sort_order, updated_at)
  values (upper(p_row->>'symbol'), p_row->>'display_name', p_row->>'asset_class', p_row->>'provider', p_row->>'upstream_symbol',
          coalesce((p_row->>'contract_size')::numeric, 1), coalesce((p_row->>'decimals')::int, 2),
          coalesce((p_row->>'is_featured')::boolean, false), coalesce((p_row->>'sort_order')::int, 1000), now())
  on conflict (symbol) do nothing;
end $$;

-- Кэши шамъҳо
create or replace function public.srv_upsert_candles(p_secret text, p_rows jsonb) returns int
language plpgsql security definer set search_path = public as $$
declare n int;
begin
  perform private.check_server(p_secret);
  insert into public.candles_cache (symbol, timeframe, source, ts, open, high, low, close, volume, fetched_at)
  select r.symbol, r.timeframe, r.source, r.ts, r.open, r.high, r.low, r.close, coalesce(r.volume, 0), now()
    from jsonb_to_recordset(p_rows) as r(symbol text, timeframe text, source text, ts bigint, open float8, high float8, low float8, close float8, volume float8)
  on conflict (symbol, timeframe, source, ts) do update
    set open = excluded.open, high = excluded.high, low = excluded.low, close = excluded.close, volume = excluded.volume, fetched_at = now();
  get diagnostics n = row_count;
  return n;
end $$;

-- Векторҳои фонӣ (триггери тағйирнопазирӣ ин тағйиротро иҷозат медиҳад)
create or replace function public.srv_set_trade_vectors(p_secret text, p_id uuid, p_candle text, p_note text) returns void
language plpgsql security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  update public.trades
     set candle_vector = coalesce(p_candle::vector(64), candle_vector),
         note_embedding = coalesce(p_note::vector(1536), note_embedding)
   where id = p_id;
end $$;

-- MT5: корбар аз рӯи хеши калид
create or replace function public.srv_mt5_profile(p_secret text, p_hash text) returns table (id uuid, default_leverage int)
language plpgsql security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  return query select p.id, p.default_leverage from public.profiles p where p.sync_api_key_hash = p_hash;
end $$;

create or replace function public.srv_mt5_find_trade(p_secret text, p_user uuid, p_ticket text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare r jsonb;
begin
  perform private.check_server(p_secret);
  select jsonb_build_object('id', t.id, 'status', t.status, 'direction', t.direction, 'entry_price', t.entry_price, 'sl', t.sl) into r
    from public.trades t where t.user_id = p_user and t.broker_ticket = p_ticket;
  return r;
end $$;

create or replace function public.srv_mt5_insert_trade(p_secret text, p_row jsonb) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  insert into public.trades select * from jsonb_populate_record(null::public.trades, p_row)
  on conflict (user_id, broker_ticket) do nothing;
  return found;
end $$;

create or replace function public.srv_mt5_close(p_secret text, p_user uuid, p_ticket text, p_exit numeric, p_closed_at timestamptz,
  p_pnl numeric, p_rr numeric, p_commission numeric, p_swap numeric) returns void
language plpgsql security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  perform public.broker_close_trade(p_user, p_ticket, p_exit, p_closed_at, p_pnl, p_rr, p_commission, p_swap);
end $$;

create or replace function public.srv_log(p_secret text, p_user uuid, p_event text, p_meta jsonb) returns void
language plpgsql security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  insert into public.user_activity_logs (user_id, event_type, metadata) values (p_user, p_event, coalesce(p_meta, '{}'::jsonb));
end $$;

-- Ҳифзи ҷой (cron)
create or replace function public.srv_maintain(p_secret text, p_max_rows int default 100000) returns jsonb
language plpgsql security definer set search_path = public as $$
declare st jsonb; pr jsonb;
begin
  perform private.check_server(p_secret);
  st := public.storage_status();
  if st->>'level' = 'ok' then return jsonb_build_object('status', st, 'pruned', null); end if;
  pr := public.prune_regenerable_data(p_max_rows);
  return jsonb_build_object('before', st, 'pruned', pr, 'after', public.storage_status());
end $$;

do $$
declare f text;
begin
  foreach f in array array[
    'srv_upsert_instrument(text,jsonb)', 'srv_upsert_candles(text,jsonb)', 'srv_set_trade_vectors(text,uuid,text,text)',
    'srv_mt5_profile(text,text)', 'srv_mt5_find_trade(text,uuid,text)', 'srv_mt5_insert_trade(text,jsonb)',
    'srv_mt5_close(text,uuid,text,numeric,timestamptz,numeric,numeric,numeric,numeric)', 'srv_log(text,uuid,text,jsonb)', 'srv_maintain(text,int)'] loop
    execute format('revoke all on function public.%s from public', f);
    execute format('grant execute on function public.%s to anon, authenticated', f);
  end loop;
end $$;
