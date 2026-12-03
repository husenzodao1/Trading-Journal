-- =====================================================================
-- 012_editable_notes.sql
-- Journal annotations stay editable forever: note text, emotion, tags, discipline and
-- screenshots of past/locked trades may change; prices, size, times and PnL stay immutable.
-- =====================================================================
create or replace function public.enforce_trade_immutability() returns trigger
language plpgsql security definer set search_path = public, private as $$
declare
  user_tz text;
  bypass  text := coalesce(current_setting('app.trade_bypass', true), '');
  ann text[] := array['note','mood','tags','discipline_rules','discipline_score','screenshot_paths','candle_vector','note_embedding','updated_at'];
begin
  if bypass in ('broker_close','offload','sweep') then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  if tg_op = 'DELETE' and not private.user_exists(old.user_id) then
    return old;
  end if;
  if old.status in ('OPEN','PENDING') then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  select coalesce(p.timezone, 'Asia/Dushanbe') into user_tz from public.profiles p where p.id = old.user_id;
  user_tz := coalesce(user_tz, 'Asia/Dushanbe');
  if old.is_locked
     or (coalesce(old.closed_at, old.opened_at) at time zone user_tz)::date < (now() at time zone user_tz)::date then
    if tg_op = 'UPDATE' and (to_jsonb(new) - ann) = (to_jsonb(old) - ann) then
      return new; -- only annotations changed
    end if;
    raise exception 'History of past days is immutable' using errcode = 'P0001';
  end if;
  return case when tg_op = 'DELETE' then old else new end;
end $$;
