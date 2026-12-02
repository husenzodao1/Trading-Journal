-- =====================================================================
-- 010_orders_autoclose_notes.sql
-- 1) Limit orders: status PENDING + order_type ('market' | 'limit').
-- 2) Automatic SL/TP close: the server (sweeper) walks candles since the last
--    check and closes the trade at SL/TP (close_reason). Runs from pg_cron every
--    2 minutes through pg_net → /api/cron/sweep (works even when the apps are closed).
-- 3) Immutability now applies only to CLOSED trades: open/pending positions
--    from previous days can still be closed or cancelled.
-- 4) Free-form day notes (notes) next to trade notes.
-- =====================================================================

alter table public.trades drop constraint if exists trades_status_check;
alter table public.trades add constraint trades_status_check check (status in ('OPEN','CLOSED','PENDING'));
alter table public.trades add column if not exists order_type text not null default 'market';
alter table public.trades drop constraint if exists trades_order_type_check;
alter table public.trades add constraint trades_order_type_check check (order_type in ('market','limit'));
alter table public.trades add column if not exists close_reason text;
alter table public.trades add column if not exists last_checked_at timestamptz;
create index if not exists trades_live_idx on public.trades (status) where status in ('OPEN','PENDING');

create or replace function public.enforce_trade_immutability() returns trigger
language plpgsql security definer set search_path = public, private as $$
declare
  user_tz text;
  bypass  text := coalesce(current_setting('app.trade_bypass', true), '');
begin
  if bypass in ('broker_close','offload','sweep') then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  if tg_op = 'DELETE' and not private.user_exists(old.user_id) then
    return old;
  end if;
  -- Open position or pending order: still live, may be closed/cancelled on any day
  if old.status in ('OPEN','PENDING') then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  select coalesce(p.timezone, 'Asia/Dushanbe') into user_tz from public.profiles p where p.id = old.user_id;
  user_tz := coalesce(user_tz, 'Asia/Dushanbe');

  if old.is_locked
     or (coalesce(old.closed_at, old.opened_at) at time zone user_tz)::date < (now() at time zone user_tz)::date then
    if tg_op = 'UPDATE' then
      if (to_jsonb(new) - 'candle_vector' - 'note_embedding' - 'updated_at')
         = (to_jsonb(old) - 'candle_vector' - 'note_embedding' - 'updated_at') then
        return new;
      end if;
    end if;
    raise exception 'History of past days is immutable' using errcode = 'P0001';
  end if;
  return case when tg_op = 'DELETE' then old else new end;
end $$;

-- Sweeper: all live trades (every user)
create or replace function public.srv_sweep_candidates(p_secret text) returns jsonb
language plpgsql stable security definer set search_path = public as $$
begin
  perform private.check_server(p_secret);
  return coalesce((select jsonb_agg(to_jsonb(t) - 'candle_vector' - 'note_embedding')
    from public.trades t where t.status in ('OPEN','PENDING')), '[]'::jsonb);
end $$;

-- Sweeper: apply a fill / close (only for live trades, only whitelisted columns)
create or replace function public.srv_trade_transition(p_secret text, p_id uuid, p_patch jsonb) returns jsonb
language plpgsql security definer set search_path = public as $$
declare r public.trades;
begin
  perform private.check_server(p_secret);
  perform set_config('app.trade_bypass', 'sweep', true);
  update public.trades t set
    status          = coalesce(p_patch->>'status', t.status),
    opened_at       = coalesce((p_patch->>'opened_at')::timestamptz, t.opened_at),
    session         = coalesce(p_patch->>'session', t.session),
    exit_price      = case when p_patch ? 'exit_price' then (p_patch->>'exit_price')::numeric else t.exit_price end,
    closed_at       = case when p_patch ? 'closed_at' then (p_patch->>'closed_at')::timestamptz else t.closed_at end,
    pnl             = coalesce((p_patch->>'pnl')::numeric, t.pnl),
    rr              = coalesce((p_patch->>'rr')::numeric, t.rr),
    margin          = coalesce((p_patch->>'margin')::numeric, t.margin),
    close_reason    = coalesce(p_patch->>'close_reason', t.close_reason),
    last_checked_at = coalesce((p_patch->>'last_checked_at')::timestamptz, now()),
    updated_at      = now()
  where t.id = p_id and t.status in ('OPEN','PENDING')
  returning * into r;
  perform set_config('app.trade_bypass', '', true);
  return case when r.id is null then null else to_jsonb(r) - 'candle_vector' - 'note_embedding' end;
end $$;
revoke all on function public.srv_sweep_candidates(text) from public;
revoke all on function public.srv_trade_transition(text, uuid, jsonb) from public;
grant execute on function public.srv_sweep_candidates(text) to anon, authenticated;
grant execute on function public.srv_trade_transition(text, uuid, jsonb) to anon, authenticated;

-- Free-form notes (per day)
create table if not exists public.notes (
  id               uuid primary key default gen_random_uuid(),
  user_id          uuid not null references auth.users(id) on delete cascade,
  day              date not null,
  title            text not null default '',
  body             text not null default '',
  mood             text,
  tags             text[] not null default '{}',
  screenshot_paths text[] not null default '{}',
  created_at       timestamptz not null default now(),
  updated_at       timestamptz not null default now()
);
create index if not exists notes_user_day_idx on public.notes (user_id, day desc);
alter table public.notes enable row level security;
drop policy if exists notes_own on public.notes;
create policy notes_own on public.notes for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

-- Scheduler: every 2 minutes call the API sweeper (secret read inside the DB, never stored in this file)
create extension if not exists pg_net;
create extension if not exists pg_cron;
create or replace function private.call_sweep() returns void
language plpgsql security definer set search_path = private, public, net as $$
declare s text; u text;
begin
  select value into s from private.app_secrets where key = 'server_rpc_secret';
  select value into u from private.app_secrets where key = 'app_url';
  if s is null or u is null then return; end if;
  perform net.http_post(url := u || '/api/cron/sweep', headers := jsonb_build_object('content-type','application/json','x-server-secret', s), body := '{}'::jsonb, timeout_milliseconds := 55000);
end $$;
revoke all on function private.call_sweep() from public, anon, authenticated;
select cron.unschedule(jobid) from cron.job where jobname = 'trade-sweep';
select cron.schedule('trade-sweep', '*/2 * * * *', $$select private.call_sweep()$$);
