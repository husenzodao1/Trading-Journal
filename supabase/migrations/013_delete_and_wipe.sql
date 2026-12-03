-- =====================================================================
-- 013_delete_and_wipe.sql
-- 1) The owner may delete any trade (swipe-to-delete with confirmation in the app).
--    Editing prices/PnL of past trades stays forbidden.
-- 2) srv_wipe_user: «Delete data» in settings — removes every trade, note, chat,
--    taxonomy, archive record and activity log of one user (the account itself stays).
-- =====================================================================
create or replace function public.enforce_trade_immutability() returns trigger
language plpgsql security definer set search_path = public, private as $$
declare
  user_tz text;
  bypass  text := coalesce(current_setting('app.trade_bypass', true), '');
  ann text[] := array['note','mood','tags','discipline_rules','discipline_score','screenshot_paths','candle_vector','note_embedding','updated_at'];
begin
  if tg_op = 'DELETE' then return old; end if;
  if bypass in ('broker_close','offload','sweep') then return new; end if;
  if old.status in ('OPEN','PENDING') then return new; end if;
  select coalesce(p.timezone, 'Asia/Dushanbe') into user_tz from public.profiles p where p.id = old.user_id;
  user_tz := coalesce(user_tz, 'Asia/Dushanbe');
  if old.is_locked
     or (coalesce(old.closed_at, old.opened_at) at time zone user_tz)::date < (now() at time zone user_tz)::date then
    if (to_jsonb(new) - ann) = (to_jsonb(old) - ann) then return new; end if;
    raise exception 'History of past days is immutable' using errcode = 'P0001';
  end if;
  return new;
end $$;

create or replace function public.srv_wipe_user(p_secret text, p_user uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
declare n_trades int; n_notes int; n_convs int;
begin
  perform private.check_server(p_secret);
  delete from public.trades where user_id = p_user; get diagnostics n_trades = row_count;
  delete from public.notes where user_id = p_user; get diagnostics n_notes = row_count;
  delete from public.ai_conversations where user_id = p_user; get diagnostics n_convs = row_count;
  delete from public.offloaded_trades where user_id = p_user;
  delete from public.user_activity_logs where user_id = p_user;
  return jsonb_build_object('trades', n_trades, 'notes', n_notes, 'chats', n_convs);
end $$;
revoke all on function public.srv_wipe_user(text, uuid) from public;
grant execute on function public.srv_wipe_user(text, uuid) to anon, authenticated;
