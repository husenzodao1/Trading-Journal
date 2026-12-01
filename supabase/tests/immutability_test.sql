-- Санҷишҳои тағйирнопазирӣ, RLS, векторҳо ва offload
\set ON_ERROR_STOP 1
insert into auth.users values ('11111111-1111-1111-1111-111111111111','a@x'), ('22222222-2222-2222-2222-222222222222','b@x');
select count(*) as profiles from public.profiles;
select count(*) as taxonomies from public.user_taxonomies;
select count(*) as featured from public.instrument_catalog where is_featured;

insert into public.trades (id,user_id,pair,direction,entry_price,exit_price,lot,opened_at,closed_at,pnl,note,status)
values ('aaaaaaaa-0000-0000-0000-000000000001','11111111-1111-1111-1111-111111111111','XAUUSD','BUY',2650,2660,0.5, now() - interval '3 days', now() - interval '3 days', 500,'old','CLOSED'),
       ('aaaaaaaa-0000-0000-0000-000000000002','11111111-1111-1111-1111-111111111111','XAUUSD','SELL',2650,2640,0.5, now(), now(), 500,'today','CLOSED'),
       ('aaaaaaaa-0000-0000-0000-000000000003','11111111-1111-1111-1111-111111111111','EURUSD','BUY',1.05,1.06,1, now() - interval '200 days', now() - interval '200 days', -120,'very old','CLOSED');

-- Динамикӣ: ҳар рамз (масалан NVDA) пас аз ensure қабул мешавад
insert into public.instrument_catalog (symbol,display_name,asset_class,provider,upstream_symbol) values ('NVDA','NVIDIA','stock','yahoo','NVDA');

-- 1) савдои имрӯза таҳрир мешавад
update public.trades set note='edited' where id='aaaaaaaa-0000-0000-0000-000000000002';
-- 2) савдои кӯҳна: таҳрир рад
do $$ begin
  update public.trades set note='hack' where id='aaaaaaaa-0000-0000-0000-000000000001';
  raise exception 'FAIL: past trade was editable';
exception when sqlstate 'P0001' then raise notice 'OK past update blocked: %', sqlerrm; end $$;
-- 3) нест кардан рад
do $$ begin
  delete from public.trades where id='aaaaaaaa-0000-0000-0000-000000000001';
  raise exception 'FAIL: past trade deletable';
exception when sqlstate 'P0001' then raise notice 'OK past delete blocked'; end $$;
-- 4) вектор иҷозат дорад
update public.trades set candle_vector = array_fill(0.125::real, array[64])::vector where id='aaaaaaaa-0000-0000-0000-000000000001';
-- 5) қулф → дигар таҳрир намешавад
update public.trades set is_locked=true, locked_at=now() where id='aaaaaaaa-0000-0000-0000-000000000002';
do $$ begin
  update public.trades set note='x' where id='aaaaaaaa-0000-0000-0000-000000000002';
  raise exception 'FAIL: locked editable';
exception when sqlstate 'P0001' then raise notice 'OK locked blocked'; end $$;

-- RLS: корбари B савдоҳои A-ро намебинад
set role authenticated;
select set_config('request.jwt.claim.sub','22222222-2222-2222-2222-222222222222', false);
select count(*) as b_sees from public.trades;
select set_config('request.jwt.claim.sub','11111111-1111-1111-1111-111111111111', false);
select count(*) as a_sees from public.trades;
select id, round(cosine::numeric,3) cos from public.match_similar_trades(array_fill(0.125::real, array[64])::vector, 'XAUUSD', null, 5);
select public.storage_status()->>'level' as level;
select * from public.offload_candidates(10);
-- offload ҳангоми ҳолати ok рад мешавад
do $$ begin
  perform public.confirm_offload(array['aaaaaaaa-0000-0000-0000-000000000003'::uuid], array['checksum123']);
  raise exception 'FAIL offload allowed while ok';
exception when sqlstate 'P0001' then raise notice 'OK offload refused when db not full'; end $$;
reset role;
-- ҳадди база хурд → ҳолати hard
update public.app_config set value='1'::jsonb where key='db_size_limit_mb';
set role authenticated;
select public.storage_status()->>'level' as level_after;
select public.confirm_offload(array['aaaaaaaa-0000-0000-0000-000000000003'::uuid], array['checksum123'], 'Pixel') as offloaded;
select pair, pnl from public.offloaded_trades;
select count(*) as remaining from public.trades;
reset role;
select public.prune_regenerable_data(1000);

-- 007: функсияҳои серверӣ бе service_role
insert into private.app_secrets values ('server_rpc_secret', 'test-secret-0123456789-0123456789-xyz') on conflict (key) do update set value = excluded.value;
set role anon;
select count(*) as anon_catalog_read from public.instrument_catalog;
do $$ begin
  perform public.srv_upsert_candles('wrong-secret-0123456789-0123456789', '[]'::jsonb);
  raise exception 'FAIL: wrong secret accepted';
exception when sqlstate '42501' then raise notice 'OK wrong secret rejected'; end $$;
select public.srv_upsert_candles('test-secret-0123456789-0123456789-xyz', '[{"symbol":"BTCUSDT","timeframe":"M15","source":"okx","ts":1000,"open":1,"high":2,"low":0.5,"close":1.5,"volume":10}]'::jsonb) as candles_written;
select public.srv_upsert_instrument('test-secret-0123456789-0123456789-xyz', '{"symbol":"pepeusdt","display_name":"PEPE","asset_class":"crypto_perp","provider":"okx_swap","upstream_symbol":"PEPE-USDT-SWAP","contract_size":1,"decimals":7}'::jsonb);
select symbol, decimals from public.instrument_catalog where symbol = 'PEPEUSDT';
select public.srv_mt5_insert_trade('test-secret-0123456789-0123456789-xyz', jsonb_build_object('id', gen_random_uuid(), 'user_id', '11111111-1111-1111-1111-111111111111', 'broker_ticket', 'mt5:42', 'source','mt5','pair','XAUUSD','direction','BUY','timeframe','M15','entry_price',2650,'lot',0.5,'leverage',500,'margin',0,'commission',0,'swap',0,'pnl',0,'rr',0,'status','OPEN','opened_at', now(),'session','London','note','','tags','{}','discipline_rules','[]','discipline_score',0,'screenshot_paths','{}','is_locked',false,'created_at',now(),'updated_at',now())) as mt5_inserted;
select (public.srv_mt5_find_trade('test-secret-0123456789-0123456789-xyz', '11111111-1111-1111-1111-111111111111', 'mt5:42'))->>'status' as mt5_status;
select public.srv_maintain('test-secret-0123456789-0123456789-xyz', 10)->'pruned' is not null as maintain_ran;
do $$ begin
  perform * from private.app_secrets;
  raise exception 'FAIL: anon can read secrets';
exception when insufficient_privilege then raise notice 'OK private schema hidden'; end $$;
reset role;

-- 008: нест кардани ҳисоб бо савдоҳои қулфшуда
select count(*) as trades_before from public.trades where user_id = '11111111-1111-1111-1111-111111111111';
delete from auth.users where id = '11111111-1111-1111-1111-111111111111';
select count(*) as trades_after_account_delete from public.trades where user_id = '11111111-1111-1111-1111-111111111111';
