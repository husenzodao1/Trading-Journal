-- 016: the old one-row-per-candle table is replaced by candle_blocks (015).
-- Safety (by candle key; live candles may since have newer prices in the blocks): aborts (nothing dropped) if even one candle of the old table is missing in the blocks.
do $$
declare missing bigint;
begin
  if to_regclass('public.candles_cache') is null then return; end if;
  select count(*) into missing from (
    select symbol, timeframe, source, ts from public.candles_cache
    except
    select b.symbol, b.timeframe, b.source, u.ts
      from public.candle_blocks b cross join lateral unnest(b.ts) as u(ts)
  ) d;
  if missing > 0 then raise exception 'candles_cache has % candles not in candle_blocks — not dropping', missing; end if;
  drop table public.candles_cache;
end $$;
