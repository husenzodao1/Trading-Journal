-- =====================================================================
-- 008_allow_account_deletion.sql
-- Нест кардани ҳисоби корбар (auth.users → каскад) бояд имконпазир бошад.
-- Триггери тағйирнопазирӣ DELETE-ро танҳо вақте иҷозат медиҳад, ки соҳиби
-- савдо дигар вуҷуд надорад (яъне ин каскади нест кардани ҳисоб аст).
-- Нест кардани савдои гузашта аз ҷониби худи корбар ҳамоно манъ аст.
-- =====================================================================
create or replace function private.user_exists(p_user uuid) returns boolean
language sql stable security definer set search_path = auth, public as $$
  select exists (select 1 from auth.users u where u.id = p_user);
$$;
revoke all on function private.user_exists(uuid) from public, anon, authenticated;

create or replace function public.enforce_trade_immutability() returns trigger
language plpgsql security definer set search_path = public, private as $$
declare
  user_tz text;
  bypass  text := coalesce(current_setting('app.trade_bypass', true), '');
begin
  if bypass in ('broker_close','offload') then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  -- Каскади нест кардани ҳисоб
  if tg_op = 'DELETE' and not private.user_exists(old.user_id) then
    return old;
  end if;

  select coalesce(p.timezone, 'Asia/Dushanbe') into user_tz from public.profiles p where p.id = old.user_id;
  user_tz := coalesce(user_tz, 'Asia/Dushanbe');

  if old.is_locked
     or (old.opened_at at time zone user_tz)::date < (now() at time zone user_tz)::date then

    if tg_op = 'UPDATE' then
      if (to_jsonb(new) - 'candle_vector' - 'note_embedding' - 'updated_at')
         = (to_jsonb(old) - 'candle_vector' - 'note_embedding' - 'updated_at') then
        return new;
      end if;
    end if;

    raise exception 'Таърихи рӯзҳои гузашта тағйирнопазир аст' using errcode = 'P0001';
  end if;

  return case when tg_op = 'DELETE' then old else new end;
end $$;
