-- =====================================================================
-- 003_immutability_trigger.sql
-- Тағйирнопазирии таърих: савдои қулфшуда ё савдои рӯзҳои гузашта
-- (аз рӯи минтақаи вақти корбар) тағйир ё нест карда намешавад.
-- Истисноҳо:
--   1) пуркунии фонии candle_vector / note_embedding (дигар сутунҳо бетағйир);
--   2) бастани шабонаи OPEN → CLOSED аз брокер (MT5) тавассути RPC;
--   3) интиқоли архив ба телефон (offload) тавассути RPC-и махсус (005).
-- =====================================================================
create or replace function public.enforce_trade_immutability() returns trigger
language plpgsql as $$
declare
  user_tz text;
  bypass  text := coalesce(current_setting('app.trade_bypass', true), '');
begin
  if bypass in ('broker_close','offload') then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  select coalesce(p.timezone, 'Asia/Dushanbe') into user_tz from public.profiles p where p.id = old.user_id;
  user_tz := coalesce(user_tz, 'Asia/Dushanbe');

  if old.is_locked
     or (old.opened_at at time zone user_tz)::date < (now() at time zone user_tz)::date then

    if tg_op = 'UPDATE' then
      -- Иҷозат: танҳо векторҳо (ва updated_at) иваз шудаанд
      if (to_jsonb(new) - 'candle_vector' - 'note_embedding' - 'updated_at')
         = (to_jsonb(old) - 'candle_vector' - 'note_embedding' - 'updated_at') then
        return new;
      end if;
      -- Иҷозат: қулф кардани савдои имрӯза (is_locked false → true) аллакай боло рад мешавад, агар қулф бошад
    end if;

    raise exception 'Таърихи рӯзҳои гузашта тағйирнопазир аст' using errcode = 'P0001';
  end if;

  return case when tg_op = 'DELETE' then old else new end;
end $$;

drop trigger if exists trades_immutability on public.trades;
create trigger trades_immutability before update or delete on public.trades
  for each row execute function public.enforce_trade_immutability();

-- Бастани савдои кушода аз брокер (танҳо service_role)
create or replace function public.broker_close_trade(
  p_user uuid, p_ticket text, p_exit numeric, p_closed_at timestamptz,
  p_pnl numeric, p_rr numeric, p_commission numeric, p_swap numeric
) returns void language plpgsql security definer set search_path = public as $$
begin
  perform set_config('app.trade_bypass', 'broker_close', true);
  update public.trades
     set exit_price = p_exit, closed_at = p_closed_at, pnl = p_pnl, rr = p_rr,
         commission = p_commission, swap = p_swap, status = 'CLOSED'
   where user_id = p_user and broker_ticket = p_ticket and status = 'OPEN';
  perform set_config('app.trade_bypass', '', true);
end $$;
revoke all on function public.broker_close_trade(uuid,text,numeric,timestamptz,numeric,numeric,numeric,numeric) from public, anon, authenticated;
