-- =====================================================================
-- 001_core_schema.sql
-- Схемаи асосӣ: каталоги асбобҳо (60 пешфарз), профилҳо, савдоҳо,
-- кэши шамъҳо, таксономияҳо, телеметрия ва сӯҳбатҳои AI.
-- Идемпотентӣ: ҳамаи объектҳо бо IF NOT EXISTS / ON CONFLICT сохта мешаванд.
-- =====================================================================
create extension if not exists pgcrypto;
create extension if not exists vector;
create extension if not exists pg_trgm;

-- ---------- Каталоги асбобҳо (ҳеҷ CHECK барои рӯйхати сафед нест) ----------
create table if not exists public.instrument_catalog (
  symbol          text primary key,
  display_name    text not null,
  asset_class     text not null,          -- crypto_perp | forex | stock | index_future | commodity_future
  provider        text not null,          -- bybit_linear | yahoo | mt5
  upstream_symbol text not null,
  contract_size   numeric(18,6) not null default 1,
  decimals        int not null default 2,
  is_featured     boolean not null default false,
  sort_order      int not null default 1000,
  updated_at      timestamptz not null default now()
);
create index if not exists instrument_catalog_featured_idx on public.instrument_catalog (is_featured, sort_order);
create index if not exists instrument_catalog_trgm_idx on public.instrument_catalog using gin (symbol gin_trgm_ops);

insert into public.instrument_catalog
  (symbol, display_name, asset_class, provider, upstream_symbol, contract_size, decimals, is_featured, sort_order)
values
('BTCUSDT','BTC / USDT Perp','crypto_perp','bybit_linear','BTCUSDT',1,1,true,1),
('ETHUSDT','ETH / USDT Perp','crypto_perp','bybit_linear','ETHUSDT',1,2,true,2),
('SOLUSDT','SOL / USDT Perp','crypto_perp','bybit_linear','SOLUSDT',1,3,true,3),
('XRPUSDT','XRP / USDT Perp','crypto_perp','bybit_linear','XRPUSDT',1,4,true,4),
('BNBUSDT','BNB / USDT Perp','crypto_perp','bybit_linear','BNBUSDT',1,2,true,5),
('DOGEUSDT','DOGE / USDT Perp','crypto_perp','bybit_linear','DOGEUSDT',1,5,true,6),
('ADAUSDT','ADA / USDT Perp','crypto_perp','bybit_linear','ADAUSDT',1,4,true,7),
('TRXUSDT','TRX / USDT Perp','crypto_perp','bybit_linear','TRXUSDT',1,5,true,8),
('AVAXUSDT','AVAX / USDT Perp','crypto_perp','bybit_linear','AVAXUSDT',1,3,true,9),
('LINKUSDT','LINK / USDT Perp','crypto_perp','bybit_linear','LINKUSDT',1,3,true,10),
('TONUSDT','TON / USDT Perp','crypto_perp','bybit_linear','TONUSDT',1,4,true,11),
('SUIUSDT','SUI / USDT Perp','crypto_perp','bybit_linear','SUIUSDT',1,4,true,12),
('DOTUSDT','DOT / USDT Perp','crypto_perp','bybit_linear','DOTUSDT',1,3,true,13),
('LTCUSDT','LTC / USDT Perp','crypto_perp','bybit_linear','LTCUSDT',1,2,true,14),
('BCHUSDT','BCH / USDT Perp','crypto_perp','bybit_linear','BCHUSDT',1,2,true,15),
('NEARUSDT','NEAR / USDT Perp','crypto_perp','bybit_linear','NEARUSDT',1,3,true,16),
('APTUSDT','APT / USDT Perp','crypto_perp','bybit_linear','APTUSDT',1,3,true,17),
('UNIUSDT','UNI / USDT Perp','crypto_perp','bybit_linear','UNIUSDT',1,3,true,18),
('ICPUSDT','ICP / USDT Perp','crypto_perp','bybit_linear','ICPUSDT',1,3,true,19),
('ARBUSDT','ARB / USDT Perp','crypto_perp','bybit_linear','ARBUSDT',1,4,true,20),
('OPUSDT','OP / USDT Perp','crypto_perp','bybit_linear','OPUSDT',1,4,true,21),
('INJUSDT','INJ / USDT Perp','crypto_perp','bybit_linear','INJUSDT',1,3,true,22),
('TIAUSDT','TIA / USDT Perp','crypto_perp','bybit_linear','TIAUSDT',1,4,true,23),
('ATOMUSDT','ATOM / USDT Perp','crypto_perp','bybit_linear','ATOMUSDT',1,3,true,24),
('ETCUSDT','ETC / USDT Perp','crypto_perp','bybit_linear','ETCUSDT',1,3,true,25),
('FILUSDT','FIL / USDT Perp','crypto_perp','bybit_linear','FILUSDT',1,3,true,26),
('RENDERUSDT','RENDER / USDT Perp','crypto_perp','bybit_linear','RENDERUSDT',1,3,true,27),
('FETUSDT','FET / USDT Perp','crypto_perp','bybit_linear','FETUSDT',1,4,true,28),
('AAVEUSDT','AAVE / USDT Perp','crypto_perp','bybit_linear','AAVEUSDT',1,2,true,29),
('WIFUSDT','WIF / USDT Perp','crypto_perp','bybit_linear','WIFUSDT',1,4,true,30),
('EURUSD','EUR / USD','forex','yahoo','EURUSD=X',100000,5,true,31),
('GBPUSD','GBP / USD','forex','yahoo','GBPUSD=X',100000,5,true,32),
('USDJPY','USD / JPY','forex','yahoo','USDJPY=X',100000,3,true,33),
('USDCHF','USD / CHF','forex','yahoo','USDCHF=X',100000,5,true,34),
('AUDUSD','AUD / USD','forex','yahoo','AUDUSD=X',100000,5,true,35),
('USDCAD','USD / CAD','forex','yahoo','USDCAD=X',100000,5,true,36),
('NZDUSD','NZD / USD','forex','yahoo','NZDUSD=X',100000,5,true,37),
('EURGBP','EUR / GBP','forex','yahoo','EURGBP=X',100000,5,true,38),
('EURJPY','EUR / JPY','forex','yahoo','EURJPY=X',100000,3,true,39),
('GBPJPY','GBP / JPY','forex','yahoo','GBPJPY=X',100000,3,true,40),
('EURCHF','EUR / CHF','forex','yahoo','EURCHF=X',100000,5,true,41),
('EURAUD','EUR / AUD','forex','yahoo','EURAUD=X',100000,5,true,42),
('EURCAD','EUR / CAD','forex','yahoo','EURCAD=X',100000,5,true,43),
('EURNZD','EUR / NZD','forex','yahoo','EURNZD=X',100000,5,true,44),
('GBPAUD','GBP / AUD','forex','yahoo','GBPAUD=X',100000,5,true,45),
('GBPCAD','GBP / CAD','forex','yahoo','GBPCAD=X',100000,5,true,46),
('GBPCHF','GBP / CHF','forex','yahoo','GBPCHF=X',100000,5,true,47),
('AUDJPY','AUD / JPY','forex','yahoo','AUDJPY=X',100000,3,true,48),
('CADJPY','CAD / JPY','forex','yahoo','CADJPY=X',100000,3,true,49),
('CHFJPY','CHF / JPY','forex','yahoo','CHFJPY=X',100000,3,true,50),
('XAUUSD','Тилло / USD','commodity_future','yahoo','GC=F',100,2,true,51),
('XAGUSD','Нуқра / USD','commodity_future','yahoo','SI=F',5000,3,true,52),
('XPTUSD','Платина / USD','commodity_future','yahoo','PL=F',100,2,true,53),
('XPDUSD','Палладий / USD','commodity_future','yahoo','PA=F',100,2,true,54),
('USOIL','Нафти WTI','commodity_future','yahoo','CL=F',1000,2,true,55),
('UKOIL','Нафти Brent','commodity_future','yahoo','BZ=F',1000,2,true,56),
('NATGAS','Гази табиӣ','commodity_future','yahoo','NG=F',10000,3,true,57),
('US30','Dow Jones 30','index_future','yahoo','YM=F',1,0,true,58),
('NAS100','Nasdaq 100','index_future','yahoo','NQ=F',1,2,true,59),
('SPX500','S&P 500','index_future','yahoo','ES=F',1,2,true,60)
on conflict (symbol) do nothing;

-- ---------- Профилҳо (Баланси дастӣ) ----------
create table if not exists public.profiles (
  id                   uuid primary key references auth.users(id) on delete cascade,
  manual_balance       numeric(14,2) not null default 10000,
  daily_loss_limit_pct numeric(5,2)  not null default 3.0,
  default_leverage     int           not null default 500,
  default_pair         text          not null default 'XAUUSD',
  pinned_symbols       text[]        not null default '{}',
  timezone             text          not null default 'Asia/Dushanbe',
  sync_api_key_hash    text unique,
  created_at           timestamptz   not null default now(),
  updated_at           timestamptz   not null default now()
);

-- Ҳангоми бақайдгирӣ профил худкор сохта мешавад
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id) values (new.id) on conflict (id) do nothing;
  insert into public.user_taxonomies (user_id, type, label, sort_order)
  select new.id, t.type, t.label, t.ord from (values
    ('tag','#SMC',1),('tag','#FVG',2),('tag','#London',3),('tag','#Breakout',4),('tag','#Liquidity',5),('tag','#NY',6),
    ('mood','Ором',1),('mood','Боэътимод',2),('mood','Шитобкор',3),('mood','Тарс',4),('mood','FOMO',5),
    ('rule','Бо тренд',1),('rule','SL гузошта шуд',2),('rule','Риск ≤ 1%',3),('rule','Бе хабарҳо',4)
  ) as t(type,label,ord)
  on conflict do nothing;
  return new;
end $$;

-- ---------- Савдоҳо ----------
create table if not exists public.trades (
  id                 uuid primary key default gen_random_uuid(),
  user_id            uuid not null references auth.users(id) on delete cascade,
  broker_ticket      text,
  source             text not null default 'manual',      -- manual | mt5 | import
  pair               text not null references public.instrument_catalog(symbol) on update cascade,
  direction          text not null check (direction in ('BUY','SELL')),
  timeframe          text not null default 'M15',
  entry_price        numeric(20,8) not null,
  exit_price         numeric(20,8),
  sl                 numeric(20,8),
  tp                 numeric(20,8),
  lot                numeric(14,4) not null check (lot > 0),
  leverage           int not null default 500 check (leverage > 0),
  margin             numeric(16,2) not null default 0,
  commission         numeric(14,2) not null default 0,
  swap               numeric(14,2) not null default 0,
  pnl                numeric(16,2) not null default 0,
  rr                 numeric(8,2)  not null default 0,
  status             text not null default 'CLOSED' check (status in ('OPEN','CLOSED')),
  opened_at          timestamptz not null,
  closed_at          timestamptz,
  session            text not null default 'London' check (session in ('Asia','London','NewYork')),
  note               text not null default '',
  mood               text,
  tags               text[] not null default '{}',
  discipline_rules   jsonb not null default '[]'::jsonb,
  discipline_score   int not null default 0,
  screenshot_paths   text[] not null default '{}',
  is_locked          boolean not null default false,
  locked_at          timestamptz,
  candle_vector      vector(64),
  note_embedding     vector(1536),
  created_at         timestamptz not null default now(),
  updated_at         timestamptz not null default now(),
  unique (user_id, broker_ticket)
);
create index if not exists trades_user_opened_idx on public.trades (user_id, opened_at desc);
create index if not exists trades_user_pair_idx   on public.trades (user_id, pair, opened_at desc);
create index if not exists trades_tags_gin        on public.trades using gin (tags);
create index if not exists trades_note_trgm       on public.trades using gin (note gin_trgm_ops);
create index if not exists trades_candle_vec_hnsw on public.trades using hnsw (candle_vector vector_cosine_ops);
create index if not exists trades_note_emb_hnsw   on public.trades using hnsw (note_embedding vector_cosine_ops);

-- ---------- Кэши доимии шамъҳо ----------
create table if not exists public.candles_cache (
  symbol     text not null,
  timeframe  text not null,
  source     text not null,
  ts         bigint not null,               -- UNIX сония (UTC)
  open       double precision not null,
  high       double precision not null,
  low        double precision not null,
  close      double precision not null,
  volume     double precision not null default 0,
  fetched_at timestamptz not null default now(),
  primary key (symbol, timeframe, source, ts)
);
create index if not exists candles_cache_lookup_idx on public.candles_cache (symbol, timeframe, source, ts desc);
create index if not exists candles_cache_fetched_idx on public.candles_cache (fetched_at);

-- ---------- Таксономияҳои корбар (тег / ҳолат / қоида) ----------
create table if not exists public.user_taxonomies (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null references auth.users(id) on delete cascade,
  type       text not null check (type in ('tag','mood','rule')),
  label      text not null,
  sort_order int not null default 100,
  unique (user_id, type, label)
);

-- ---------- Телеметрияи рафтор (барои ошкор кардани хатогиҳо) ----------
create table if not exists public.user_activity_logs (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references auth.users(id) on delete cascade,
  event_type text not null,
  pair       text,
  trade_id   uuid,
  metadata   jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists activity_user_time_idx on public.user_activity_logs (user_id, created_at desc);

-- ---------- AI ----------
create table if not exists public.ai_conversations (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null references auth.users(id) on delete cascade,
  title      text not null default 'Чати нав',
  category   text not null default 'Таҳлил',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists ai_conv_user_idx on public.ai_conversations (user_id, updated_at desc);

create table if not exists public.ai_messages (
  id              uuid primary key default gen_random_uuid(),
  conversation_id uuid not null references public.ai_conversations(id) on delete cascade,
  user_id         uuid not null references auth.users(id) on delete cascade,
  role            text not null check (role in ('user','assistant','tool','system')),
  content         text not null default '',
  attachments     jsonb not null default '[]'::jsonb,
  ui_blocks       jsonb not null default '[]'::jsonb,
  created_at      timestamptz not null default now()
);
create index if not exists ai_msg_conv_idx on public.ai_messages (conversation_id, created_at);

-- Триггери бақайдгирӣ (баъд аз сохтани user_taxonomies)
drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- updated_at худкор
create or replace function public.touch_updated_at() returns trigger language plpgsql as $$
begin new.updated_at = now(); return new; end $$;
drop trigger if exists profiles_touch on public.profiles;
create trigger profiles_touch before update on public.profiles for each row execute function public.touch_updated_at();
drop trigger if exists trades_touch on public.trades;
create trigger trades_touch before update on public.trades for each row execute function public.touch_updated_at();
