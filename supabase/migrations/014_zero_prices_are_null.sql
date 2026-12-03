-- =====================================================================
-- 014_zero_prices_are_null.sql
-- A price of 0 is never real: SL / TP / exit = 0 means «not set». Guards against
-- clients or servers that coerce null → 0 (which made the sweeper close a trade at «TP 0.00»).
-- =====================================================================
create or replace function public.normalize_trade_prices() returns trigger
language plpgsql as $$
begin
  if new.sl is not null and new.sl <= 0 then new.sl := null; end if;
  if new.tp is not null and new.tp <= 0 then new.tp := null; end if;
  if new.exit_price is not null and new.exit_price <= 0 and new.status <> 'CLOSED' then new.exit_price := null; end if;
  return new;
end $$;
drop trigger if exists trades_normalize_prices on public.trades;
create trigger trades_normalize_prices before insert or update on public.trades
  for each row execute function public.normalize_trade_prices();
