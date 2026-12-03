-- 015: everything written is compressed automatically; candle history is kept forever.
--
-- 1) Candles: one row per candle (≈280 B with row header + 3 indexes) → one row per block of 512 candles
--    stored as column arrays (ts, o, h, l, c, v). Arrays are TOASTed with lz4, so every block is compressed
--    on write without any work from the app. Reads/writes keep their old entry points:
--      srv_upsert_candles(p_secret, p_rows)  — same signature, now merges into blocks
--      candles_range(symbol, tf, source, start, end, limit) — returns plain rows (used by the server)
-- 2) Every text / jsonb / array column: lz4 compression + a low TOAST target, so anything longer than
--    ~128 bytes (notes, AI answers, chart blocks, logs) is stored compressed.
-- 3) The storage-pressure job no longer deletes candles (old history must stay).

-- ---------- helpers ----------
create or replace function public.candle_tf_sec(tf text) returns integer
language sql immutable parallel safe as $$
  select case tf when 'M1' then 60 when 'M5' then 300 when 'M15' then 900 when 'M30' then 1800
                 when 'H1' then 3600 when 'H4' then 14400 when 'D1' then 86400 when 'W1' then 604800 else 3600 end
$$;

create or replace function public.candle_bucket(tf text, ts bigint) returns bigint
language sql immutable parallel safe as $$ select ts / (public.candle_tf_sec(tf)::bigint * 512) $$;

-- ---------- blocks ----------
create table if not exists public.candle_blocks (
  symbol     text not null,
  timeframe  text not null,
  source     text not null,
  bucket     bigint not null,               -- candle_bucket(timeframe, ts)
  ts         bigint[] not null,             -- sorted ascending, unique
  o          float8[] not null,
  h          float8[] not null,
  l          float8[] not null,
  c          float8[] not null,
  v          float8[] not null,
  fetched_at timestamptz not null default now(),
  primary key (symbol, timeframe, source, bucket)
);
alter table public.candle_blocks alter column ts set compression lz4;
alter table public.candle_blocks alter column o  set compression lz4;
alter table public.candle_blocks alter column h  set compression lz4;
alter table public.candle_blocks alter column l  set compression lz4;
alter table public.candle_blocks alter column c  set compression lz4;
alter table public.candle_blocks alter column v  set compression lz4;
alter table public.candle_blocks set (toast_tuple_target = 128);

alter table public.candle_blocks enable row level security;
drop policy if exists candle_blocks_read on public.candle_blocks;
create policy candle_blocks_read on public.candle_blocks for select to anon, authenticated using (true);

-- ---------- move every existing candle into blocks (nothing is lost) ----------
insert into public.candle_blocks (symbol, timeframe, source, bucket, ts, o, h, l, c, v, fetched_at)
select symbol, timeframe, source, public.candle_bucket(timeframe, ts),
       array_agg(ts order by ts), array_agg(open order by ts), array_agg(high order by ts),
       array_agg(low order by ts), array_agg(close order by ts), array_agg(volume order by ts), max(fetched_at)
  from public.candles_cache
 group by symbol, timeframe, source, public.candle_bucket(timeframe, ts)
on conflict (symbol, timeframe, source, bucket) do nothing;

-- ---------- write: merge rows into their blocks (new values win) ----------
create or replace function public.srv_upsert_candles(p_secret text, p_rows jsonb) returns integer
language plpgsql security definer set search_path = public as $$
declare n int; k record;
begin
  perform private.check_server(p_secret);
  create temp table if not exists _cin (symbol text, timeframe text, source text, ts bigint, open float8, high float8, low float8, close float8, volume float8) on commit drop;
  truncate _cin;
  insert into _cin
  select r.symbol, r.timeframe, r.source, r.ts, r.open, r.high, r.low, r.close, coalesce(r.volume, 0)
    from jsonb_to_recordset(p_rows) as r(symbol text, timeframe text, source text, ts bigint, open float8, high float8, low float8, close float8, volume float8)
   where r.ts is not null and r.open is not null and r.high is not null and r.low is not null and r.close is not null;
  get diagnostics n = row_count;
  if n = 0 then return 0; end if;

  -- one writer per block at a time (read → merge → write must not interleave)
  for k in select distinct symbol, timeframe, source, public.candle_bucket(timeframe, ts) b from _cin order by 1, 2, 3, 4 loop
    perform pg_advisory_xact_lock(hashtextextended(k.symbol || '|' || k.timeframe || '|' || k.source || '|' || k.b, 0));
  end loop;

  insert into public.candle_blocks (symbol, timeframe, source, bucket, ts, o, h, l, c, v, fetched_at)
  select symbol, timeframe, source, public.candle_bucket(timeframe, ts),
         array_agg(ts order by ts), array_agg(open order by ts), array_agg(high order by ts),
         array_agg(low order by ts), array_agg(close order by ts), array_agg(volume order by ts), now()
    from (
      select distinct on (symbol, timeframe, source, ts) symbol, timeframe, source, ts, open, high, low, close, volume
        from (
          select i.*, 0 as pri from _cin i
          union all
          select b.symbol, b.timeframe, b.source, u.ts, u.o, u.h, u.l, u.c, u.v, 1
            from public.candle_blocks b
            join (select distinct symbol, timeframe, source, public.candle_bucket(timeframe, ts) bk from _cin) kk
              on kk.symbol = b.symbol and kk.timeframe = b.timeframe and kk.source = b.source and kk.bk = b.bucket
            cross join lateral unnest(b.ts, b.o, b.h, b.l, b.c, b.v) as u(ts, o, h, l, c, v)
        ) x
       order by symbol, timeframe, source, ts, pri
    ) m
   group by symbol, timeframe, source, public.candle_bucket(timeframe, ts)
  on conflict (symbol, timeframe, source, bucket) do update
    set ts = excluded.ts, o = excluded.o, h = excluded.h, l = excluded.l, c = excluded.c, v = excluded.v, fetched_at = now();
  return n;
end $$;
revoke all on function public.srv_upsert_candles(text, jsonb) from public;
grant execute on function public.srv_upsert_candles(text, jsonb) to anon, authenticated;

-- ---------- read: plain rows for a time range (only the needed blocks are decompressed) ----------
create or replace function public.candles_range(p_symbol text, p_tf text, p_source text, p_start bigint, p_end bigint, p_limit int default 3000)
returns table (ts bigint, open float8, high float8, low float8, close float8, volume float8, fetched_at timestamptz)
language sql stable security invoker set search_path = public as $$
  select u.ts, u.o, u.h, u.l, u.c, u.v, b.fetched_at
    from public.candle_blocks b
    cross join lateral unnest(b.ts, b.o, b.h, b.l, b.c, b.v) as u(ts, o, h, l, c, v)
   where b.symbol = p_symbol and b.timeframe = p_tf and b.source = p_source
     and b.bucket between public.candle_bucket(p_tf, p_start) and public.candle_bucket(p_tf, p_end)
     and u.ts between p_start and p_end
   order by u.ts
   limit greatest(1, least(coalesce(p_limit, 3000), 5000))
$$;
grant execute on function public.candles_range(text, text, text, bigint, bigint, int) to anon, authenticated;

-- ---------- storage-pressure job: never deletes candle history any more ----------
create or replace function public.prune_regenerable_data(p_max_rows integer default 50000) returns jsonb
language plpgsql security definer set search_path = public as $$
declare c_logs int := 0;
begin
  delete from public.user_activity_logs where created_at < now() - interval '180 days';
  get diagnostics c_logs = row_count;
  return jsonb_build_object('candles', 0, 'logs', c_logs, 'ai_blocks', 0);
end $$;

-- ---------- lz4 + low TOAST target for every text / jsonb / array column ----------
do $$
declare r record;
begin
  for r in
    select c.table_name, c.column_name
      from information_schema.columns c
      join information_schema.tables t on t.table_schema = c.table_schema and t.table_name = c.table_name and t.table_type = 'BASE TABLE'
     where c.table_schema = 'public' and c.data_type in ('text', 'jsonb', 'ARRAY')
       and c.table_name <> 'candles_cache'
  loop
    execute format('alter table public.%I alter column %I set compression lz4', r.table_name, r.column_name);
  end loop;
  for r in select distinct table_name from information_schema.tables where table_schema = 'public' and table_type = 'BASE TABLE' and table_name <> 'candles_cache' loop
    execute format('alter table public.%I set (toast_tuple_target = 128)', r.table_name);
  end loop;
end $$;

-- Re-store existing large values so they are compressed with the new settings
update public.ai_messages set content = content || '', ui_blocks = ui_blocks::text::jsonb, attachments = attachments::text::jsonb;
update public.notes set body = body || '' where body is not null;
update public.user_activity_logs set metadata = metadata::text::jsonb where metadata is not null;
