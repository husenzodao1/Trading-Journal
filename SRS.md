# MASTER PRODUCTION SRS & AUTONOMOUS ENGINEERING SPECIFICATION
## Project: Universal Autonomous Futures, Stock, Index & Forex Trading Journal + AI Analyst

- **Specification Status:** Unified Final Production Master (All Versions Consolidated)
- **Target Execution Agent:** Claude Code
- **Reference Visual Prototype:** `./reference-prototype.html` (**VISUAL & INTERACTION SAMPLE ONLY** — read first before writing any UI code)
- **End-User Language Requirement:** 100% of visible UI text, dates, tooltips, toasts, empty states, error messages, and AI responses MUST be in **natural, concise Tajik (`tg`)**.
- **Production Stack:**
  - **Version Control:** GitHub (New private repository created & pushed automatically via `gh` CLI)
  - **Database / Auth / Storage / Realtime / Vector Search:** Supabase (PostgreSQL 15+ with `pgvector`, provisioned & migrated automatically via `supabase` CLI)
  - **Backend API & Web App:** Next.js 15 (App Router, Strict TypeScript, Tailwind CSS) deployed to a new **Vercel** project (`vercel` CLI)
  - **Native Android App:** **Kotlin 2.0+ & Jetpack Compose** (120Hz native physics, Hilt DI, Room offline-first, `supabase-kt`, Ktor SSE, Coil 3)
  - **100% Keyless Universal Market Data (ZERO Spot Crypto, ZERO Market API Keys):**
    1. **ALL Bybit Linear Perpetual Crypto Futures (300+ Contracts, `category=linear` ONLY — NO Spot):** Dynamic discovery & live search via `https://api.bybit.com/v5/market/instruments-info?category=linear`, candles via `/v5/market/kline?category=linear`, quotes via `/v5/market/tickers?category=linear`. **ZERO Bybit API keys, ZERO account/balance/trade fetching from Bybit.**
    2. **ALL Global Stocks, ETFs, Index Futures, Commodity Futures & Forex Pairs:** Universal live search via Yahoo Finance Search API (`https://query1.finance.yahoo.com/v1/finance/search?q=...`) + real OHLCV candles via Yahoo Finance Public Chart API (`https://query1.finance.yahoo.com/v8/finance/chart/...`), cached permanently in Supabase `candles_cache` (`< 20ms` load speed) + optional local MT5 broker sync (`mt5_watcher.py` / `JournalSync.mq5`).
    3. **60 Featured Quick-Pick Defaults:** Pre-seeded in `instrument_catalog` (`30 Top Crypto Perps`, `20 Major/Cross Forex`, `10 Metals/Energy/Index Futures`) for instant 1-tap selection, while typing ANY query searches the entire global Bybit + Yahoo universe live.
  - **Balance Mode:** 100% **Manual Balance** (`manual_balance + sum(allClosedTrades.pnl)`).
  - **AI Engine:** Provider-agnostic LLM & Vision adapter (`AI_API_KEY`, `AI_API_BASE_URL`, `AI_MODEL_NAME`, `EMBEDDING_MODEL_NAME`) trained on the entire app state, user behavioral telemetry, and mandatory inline BUY/SELL historical candlestick chart rendering.

---

## 0. AUTONOMOUS EXECUTION MANDATE & PRE-DEPLOY CREDENTIAL GATE

### 0.1 Zero-Question Autonomous Build (Phases 0 through 6)
- During **Phases 0 through 6**, **DO NOT ask the user any clarifying questions, confirmation prompts, or option menus**.
- Make all architectural, naming, library, and configuration decisions autonomously using senior-staff-engineer best practices.
- Automatically create and link the **GitHub**, **Supabase**, and **Vercel** projects; implement all SQL migrations, backend APIs, universal keyless market search & candle feeds, Next.js 15 Web App, optional MT5 sync workers, and Native Android Kotlin/Compose app; pass every single build, lint, and unit-test gate.

### 0.2 Pre-Deploy Secure Credential Gate (Phase 7 — ONLY Point Where User Input Is Requested)
- Once **Phases 0 through 6** are 100% built, compiled, and locally verified, **PAUSE right before final production Vercel deployment** and present **ONE clean, single-block secure request in Tajik** asking the user ONLY for:
  1. **Калиди API-и ИИ (`AI_API_KEY`)** (and optionally `AI_API_BASE_URL` / `AI_MODEL_NAME` if using a custom provider; auto-detect OpenAI / OpenRouter / Gemini / Anthropic if only the key is provided).
- **NEVER ask for Bybit API keys or Market Data API keys** — all market search and candle feeds are 100% keyless.
- Immediately upon receiving the key, write it ONLY to gitignored `.env.production.local`, run `npx tsx scripts/verify-credentials.ts` to test live AI completion + live Bybit Linear (`BTCUSDT`, `ETHUSDT`, dynamic search) + live Yahoo Search/Chart (`XAUUSD`/`GC=F`, `NVDA`, `AAPL`, `EURUSD`, `US30`), inject verified secrets into Vercel (`vercel env add ... production`), run `vercel --prod`, and verify the live deployment.

### 0.3 Reference Prototype Policy (`reference-prototype.html`)
- `reference-prototype.html` is **STRICTLY A VISUAL & INTERACTION SAMPLE**, NOT production code.
- **ELEVATE** the production implementation far beyond the sample: sharper typographic hierarchy, rock-solid responsiveness from 360px mobile to 4K desktop, silky 120Hz physics animations, zero layout shift, and 100% bug-free engineering while strictly preserving the flat dark minimalist aesthetic.

---

## 1. MONOREPO ARCHITECTURE

```text
/
├── reference-prototype.html            # Approved visual reference sample ONLY (read-only)
├── SRS.md                              # This unified master specification
├── .gitignore                          # Must ignore .env*, *.local, build artifacts, secrets
├── .env.example                        # Only Supabase + AI variables (ZERO market API keys)
├── scripts/
│   └── verify-credentials.ts           # Live AI + Bybit Linear + Yahoo Search/Chart health check
├── supabase/
│   └── migrations/
│       ├── 001_core_schema.sql         # instrument_catalog (60 seeded), profiles, trades, candles_cache, telemetry, AI
│       ├── 002_rls_and_storage.sql     # Strict RLS + private trade-media storage bucket
│       ├── 003_immutability_trigger.sql# PostgreSQL trigger blocking edits/deletes on past/locked trades
│       └── 004_pgvector_rpc.sql        # Vector similarity & semantic note search RPCs
├── packages/
│   └── shared-types/                   # 60 featured defaults, dynamic instrument resolver, math, Zod schemas
├── apps/
│   ├── web/                            # Next.js 15 App Router (Vercel Web + Serverless API)
│   │   ├── src/app/api/                # REST & SSE endpoints (/market/*, /trades/*, /ai/chat, /similarity, /telemetry, /sync/mt5, /export)
│   │   ├── src/components/             # Modular flat-minimal UI, universal search popover, hairline note card, AI Generative UI blocks
│   │   ├── src/lib/                    # Supabase clients, AI engine, keyless market feeds, math, similarity
│   │   └── src/hooks/                  # Velocity drawer gesture hook, back-stack hook, EaseOutExpo count-up, telemetry tracker
│   └── android/                        # Native Kotlin + Jetpack Compose Android Studio project
│       ├── app/src/main/java/com/journal/app/
│       │   ├── data/                   # Room offline DB, Supabase repo, Ktor SSE client, telemetry logger
│       │   ├── domain/                 # Universal instrument math, similarity, session classifier, use cases
│       │   └── ui/                     # Flat Design System, Screens, Universal Search Popover, Physics Drawers, Chart, AI Blocks
│       └── build.gradle.kts
└── services/
    └── mt5-sync/
        ├── mt5_watcher.py              # Optional local Windows/MT5 broker trade & candle sync daemon
        ├── JournalSync.mq5             # Optional MQL5 Expert Advisor
        ├── requirements.txt
        └── README.md                   # Concise Tajik setup guide
```

---

## 2. STRICT UI/UX DESIGN SYSTEM (IDENTICAL ON WEB & ANDROID)

Style: **Modern Fintech Dark Minimalism** (Supabase / Linear flat discipline).

### 2.1 Exact Color Tokens
| Token | Hex | Usage |
| :--- | :--- | :--- |
| `--bg-canvas` | `#0D0F13` | Main screen background |
| `--bg-surface` | `#14171D` | Cards, drawers, modals, in-app dropdown blocks, input containers |
| `--bg-elevated` | `#1A1E26` | Subtle active/hover state, selected rows |
| `--border-hairline` | `#22262F` | Standard `1px` / `1.dp` structural divider & note section bottom separators |
| `--border-active` | `#323846` | Focused input / open popover / selected card border |
| `--text-primary` | `#ECEEF2` | Main headings, values, prose |
| `--text-secondary` | `#7E8594` | Labels, metadata, timestamps |
| `--text-muted` | `#525866` | Placeholders, disabled indicators |
| `--accent-emerald` | `#3ECF8E` | Profit, BUY badge, primary CTA fill (`#0D0F13` bold text), active indicators, bull candles |
| `--danger-red` | `#E05A5A` | Loss, SELL badge, SL level, high risk badge, bear candles |
| `--warning-amber` | `#D4A359` | Medium risk badge, daily loss warning |

### 2.2 Non-Negotiable Visual Rules
1. **ZERO Gradients & ZERO Shadows:** Never use `linear-gradient`, `radial-gradient`, `box-shadow`, or Android `elevation > 0.dp`. Hierarchy is achieved strictly via `1px` (`1.dp`) borders and surface contrast (`#0D0F13` vs `#14171D`).
2. **ZERO Bullet Separators (`•`) & ZERO App Logo/Name in Header:** Top header contains ONLY the borderless animated sidebar toggle, custom in-app Universal Instrument Selector block (`XAUUSD v`), borderless Settings gear icon, and compact `#3ECF8E` `+` button (`32×32`).
3. **Typography:**
   - UI & Tajik prose: `Plus Jakarta Sans` (`400, 500, 600, 700`).
   - ALL numeric data (prices, PnL, R:R, balance, dates, times, lots, leverage, margin, percentages): `JetBrains Mono` with `tabular-nums` (`tnum`).
4. **Borderless Core Icons:** Lucide icons (`1.5px` stroke). Sidebar toggle, lock, settings, close `X`, similarity (`scan-search`), replay (`play`), fullscreen (`maximize-2`/`minimize-2`), and taxonomy add (`+`) buttons MUST have NO border and NO background box.
5. **Border Radius Discipline:** Cards & chart wrapper: `12px` (`12.dp`). Inner KPI cards, buttons, inputs: `8px` (`8.dp`). Badges/pills: `6px` (`6.dp`).
6. **100% Custom In-App Visual Selectors (ZERO Native OS `<select>` / Picker Popups):**
   - Every selector (Instruments, Timeframe, Leverage, Filter Scope, Time) MUST open as a crisp in-app flat popover block (`#14171D`, `1px solid #22262F`, `rounded-xl`, `0` shadow).
   - **Universal Searchable Instrument Popover (`GET /api/market/search`):**
     - Empty search shows user's pinned/recent symbols + the **60 Featured Quick-Pick Defaults** with clean horizontal category tabs: `Асосӣ (60)` | `Крипто` | `Форекс` | `Индекс ва Металл` | `Стокҳо`.
     - Typing `>= 1` character (debounced `220ms`) searches **ALL 300+ Bybit Linear Crypto Perpetuals** AND **ALL global Stocks (`AAPL`, `NVDA`, `TSLA`, `MSFT`, `AMZN`, etc.), ETFs, Indices, Commodities, and Forex pairs** via Yahoo Finance Search API.
     - Selecting ANY searched symbol registers it in `instrument_catalog`, loads its real candlestick chart, and allows logging trades on it immediately.
7. **Icons-Only Bottom Navigation Bar:**
   - Fixed `56px` (`56.dp`) bar (`#0D0F13`, `1px` top border `#22262F`) with **ONLY 4 icons and ZERO text labels underneath**: Chart (`candlestick-chart`), Dashboard (`bar-chart-2`), Calendar (`calendar`), AI (`sparkles`).
   - Smooth spring-animated `2px` `#3ECF8E` top indicator line sliding to the active tab.
8. **Physics Velocity Drawer Gestures & Motion:**
   - 1:1 finger-tracking velocity swipe to open/close BOTH the **Left Trades Drawer** and **AI History Drawer** (when swiping right from non-scrolling areas, from left `24px` edge of chart, or when horizontal strips are at `scrollLeft <= 1`).
   - Velocity snap math: snap OPEN if `(v > 0.35 && dx > 25)` OR `openProgress > 0.35`; snap CLOSED if `(v < -0.35 && dx < -25)` OR `openProgress < 0.65`; settle duration `clamp(160, 320 - |v|*100, 320)ms`.
   - Animated sidebar vector icon (`20×20`, `1.5px` stroke): inner vertical bar glides smoothly left↔right synced with drawer state.
   - `EaseOutExpo` (`1 - 2^(-10t)`) number count-up from `0` on all KPIs and trade metrics.
9. **Step-by-Step Back Navigation Stack:**
   - Strict priority order: `Image Lightbox` → `Modals / Popovers` → `Left Drawer` → `Fullscreen Chart` → `Previous Tab`.
   - Inside fullscreen AI Chat: 1st Back shows toast `"Барои баромадан бори дигар пахш кунед"`; 2nd Back within `2000ms` exits to previous tab.

### 2.3 Screen-by-Screen Functional Specification
1. **Left Trades Drawer:** Search input + borderless filter toggle (`Натиҷа`, `Самт`, `Майдон`) + trades grouped strictly under uppercase date headers (`30 НОЯ 2026`, `29 НОЯ 2026` — NO repeated date inside rows). Active row has `2px` `#3ECF8E` left bar. NO AI button inside this drawer.
2. **Screen 1 — Chart & Trade Inspector:**
   - **Control Strip:** Left `<` `[Line 1: BUY 14:15 | Line 2: 30 Ноя 2026]` `>` (no duplicate pair dropdown); Right custom in-app Timeframe block (`M15 v`), borderless Similarity icon (`scan-search`), borderless Replay icon (`play`; Replay `Step`, `1x/2x`, `Reset`, live `Replay PnL` stay hidden until Replay is active).
   - **8 Separate Metric Cards (`4×2` grid):** `Даромад`, `Баромад`, `Stop-Loss`, `Take-Profit`, `Ҳаҷм`, `Плечо`, `R:R`, `PnL` (`PnL` and `R:R` visually prominent). Tapping `Даромад/Баромад/SL/TP` toggles chart price lines.
   - **Separated Chart Card (`mx-3 rounded-xl border #22262F bg #14171D`):**
     - Compact height `230px` (mobile) / `280px` (desktop), borderless `maximize-2`/`minimize-2` fullscreen button in top-right.
     - **Discrete Tap-Only Inspection:** `ENTRY/EXIT/SL/TP` horizontal lines and OHLC pill are HIDDEN by default and NEVER trigger during vertical page scroll or chart panning; revealed ONLY on intentional tap (`distance < 6px`, `duration < 300ms`).
   - **Minimalist Hairline-Separated Note Card (`mx-3 rounded-xl border #22262F bg #14171D`):**
     - Each sub-section cleanly separated by a **`1px` bottom hairline divider (`border-b border-[#22262F]`)**, with NO bottom border on the final section:
       1. Header (`Заметка` + Lock icon)
       2. `#Тегҳо` single horizontal scrollable strip (`LazyRow` / `overflow-x-auto`) + separate borderless `+` at far right end
       3. `Ҳолати равонӣ` single horizontal scrollable strip + separate borderless `+` at far right end
       4. `Интизом` single horizontal scrollable strip + separate borderless `+` at far right end
       5. Note body: for today's unlocked trade, compact `+ Заметка` trigger (expands full textarea + `Сабт` + screenshot upload/Lightbox); for past/locked trades, strictly immutable read-only prose + clickable screenshot thumbnails.
   - **Empty Instrument State:** Clean centered card (`"Барои ин асбоб ҳанӯз сабт нест"`) with `+ Сабти аввал` CTA while still allowing live chart viewing.
3. **Screen 2 — Dashboard:**
   - Header with **Manual Current Balance (`Баланси ҷорӣ`)** (`manual_balance + all_closed_pnl`).
   - Top slim `2px` **Daily Loss Guardrail** bar, `2×2` KPI cards (`Фоидаи соф`, `Win Rate`, `Profit Factor`, `Макс. просадка`), interactive Equity Curve (auto-thinned X-axis labels), Session Breakdown (`Осиё`, `Лондон`, `Ню-Йорк`), Discipline Impact (`100% риоя` vs `Вайронкунӣ`), and Psychology/Tags Breakdown.
4. **Screen 3 — Calendar:**
   - `2×2` monthly KPI cards (`Натиҷаи моҳ`, `Рӯзҳои фаъол`, `Рӯзҳои фоида`, `Беҳтарин рӯз`).
   - Mobile (`< 768px`): 7-column calendar grid (`Душ–Якш`) + interactive **Day & Weekly Summary** detail card below.
   - Desktop (`>= 768px`): 8-column grid with `Ҳафта` weekly summary column.
5. **Screen 4 — Fullscreen AI Analyst Chat:**
   - Main header & bottom nav completely hidden.
   - Top bar: animated borderless History Drawer icon, subtle chat title, borderless New Chat (`square-pen`) icon.
   - AI History Drawer: search + category filter + date-grouped chats (**ZERO user account/avatar footer**).
   - Bottom input: `#14171D` `rounded-xl` `border #22262F`, auto-growing textarea, borderless `+` image/screenshot attach icon, `#3ECF8E` Send/Stop button (**NO voice, NO reasoning, NO web search toggles**).
   - **Mandatory Trade History Chart Rendering:** Whenever viewing/querying trade history (`историяи трейдҳо`), specific trades, or past days, AI MUST render `inline_chart` candlestick blocks showing the exact BUY/SELL moment.
6. **Modals (`+ New Trade` & `Settings`):**
   - **New Trade:** `BUY/SELL` toggle, `Entry/Exit/SL/TP`, `Lot`, in-app `Leverage` block, real-time auto-computed **Margin**, **R:R**, **PnL**, horizontal scrollable Mood/Tags/Discipline strips (each with borderless `+` at end), Note, Screenshot upload.
   - **Settings:** Manual Initial Balance (`$`), Daily Loss Limit (`%`), Default Leverage block, Optional MT5 Sync API Key generator/copy, Export JSON/CSV, Import JSON, Logout.

---

## 3. FEATURED DEFAULTS (60) + UNIVERSAL DYNAMIC INSTRUMENT MATH

The 60 instruments below are pre-seeded as `is_featured = true`. **NO database `CHECK` constraint or frontend whitelist may block other symbols** — ANY symbol found via `/api/market/search` is dynamically registered in `instrument_catalog`.

- **30 Featured Crypto Linear Perpetuals (Bybit `category=linear`, `contractSize = 1`):**
  `BTCUSDT`, `ETHUSDT`, `SOLUSDT`, `XRPUSDT`, `BNBUSDT`, `DOGEUSDT`, `ADAUSDT`, `TRXUSDT`, `AVAXUSDT`, `LINKUSDT`, `TONUSDT`, `SUIUSDT`, `DOTUSDT`, `LTCUSDT`, `BCHUSDT`, `NEARUSDT`, `APTUSDT`, `UNIUSDT`, `ICPUSDT`, `ARBUSDT`, `OPUSDT`, `INJUSDT`, `TIAUSDT`, `ATOMUSDT`, `ETCUSDT`, `FILUSDT`, `RENDERUSDT`, `FETUSDT`, `AAVEUSDT`, `WIFUSDT`.
- **20 Featured Forex Pairs (Yahoo `=X`, `contractSize = 100000`):**
  `EURUSD`, `GBPUSD`, `USDJPY`, `USDCHF`, `AUDUSD`, `USDCAD`, `NZDUSD`, `EURGBP`, `EURJPY`, `GBPJPY`, `EURCHF`, `EURAUD`, `EURCAD`, `EURNZD`, `GBPAUD`, `GBPCAD`, `GBPCHF`, `AUDJPY`, `CADJPY`, `CHFJPY`.
- **10 Featured Metals, Energy & Index Futures (Yahoo `=F`):**
  `XAUUSD` (`GC=F`, `100`), `XAGUSD` (`SI=F`, `5000`), `XPTUSD` (`PL=F`, `100`), `XPDUSD` (`PA=F`, `100`), `USOIL` (`CL=F`, `1000`), `UKOIL` (`BZ=F`, `1000`), `NATGAS` (`NG=F`, `10000`), `US30` (`YM=F`, `1`), `NAS100` (`NQ=F`, `1`), `SPX500` (`ES=F`, `1`).
- **Dynamic Searched Instruments:**
  - Bybit Linear Perp → `asset_class = 'crypto_perp'`, `provider = 'bybit_linear'`, `contract_size = 1`, `decimals` from `tickSize`.
  - Stock / ETF (`EQUITY`/`ETF`) → `asset_class = 'stock'`, `provider = 'yahoo'`, `contract_size = 1`, `decimals = 2`.
  - Index / Commodity Future (`INDEX`/`FUTURE`) → `asset_class = 'index_future' | 'commodity_future'`, `provider = 'yahoo'`, `contract_size = 1`, `decimals = 2`.
  - Forex (`CURRENCY`) → `asset_class = 'forex'`, `provider = 'yahoo'`, `contract_size = 100000`, `decimals = JPY ? 3 : 5`.
- **Universal Formulas:**
  - `dir = direction === 'BUY' ? 1 : -1`
  - `margin = (entry * lot * contract_size) / leverage` (USD-base FX: `(lot * 100000) / leverage`)
  - `grossPnl = dir * (exit - entry) * lot * contract_size` (divided by `exit` for JPY/CHF/CAD quote FX)
  - `netPnl = grossPnl + swap - commission`
  - `rr = sl && Math.abs(entry - sl) > 0 ? round((dir * (exit - entry)) / Math.abs(entry - sl), 2) : 0`
  - `session` (UTC `opened_at`): `00:00–07:59` & `22:00–23:59` → `Asia`; `08:00–12:59` → `London`; `13:00–21:59` → `NewYork`.
  - `currentBalance = profile.manual_balance + sum(allClosedTrades.pnl)`.

---

## 4. SUPABASE DATABASE SCHEMA, RLS & IMMUTABILITY

Generate 4 idempotent migrations in `/supabase/migrations/`:

1. **`001_core_schema.sql`** (enable `pgcrypto`, `vector`):
   - `instrument_catalog(symbol PK, display_name, asset_class, provider, upstream_symbol, contract_size, decimals, is_featured, sort_order, updated_at)` — seeded with all 60 featured defaults via `INSERT ... ON CONFLICT DO NOTHING`.
   - `profiles(id PK FK auth.users, manual_balance numeric(14,2) default 10000, daily_loss_limit_pct numeric(5,2) default 3.0, default_leverage int default 500, default_pair text default 'XAUUSD', pinned_symbols text[], timezone text default 'Asia/Dushanbe', sync_api_key_hash text unique, created_at, updated_at)`.
   - `trades(id PK, user_id, broker_ticket, source, pair FK instrument_catalog(symbol), direction, timeframe, entry_price, exit_price, sl, tp, lot, leverage, margin, commission, swap, pnl, rr, status, opened_at, closed_at, session, note, mood, tags text[], discipline_rules jsonb, discipline_score int, screenshot_paths text[], is_locked boolean default false, locked_at, candle_vector vector(64), note_embedding vector(1536), created_at, updated_at, UNIQUE(user_id, broker_ticket))` + HNSW vector indexes & GIN tag index.
   - `candles_cache(symbol, timeframe, source, ts PK, open, high, low, close, volume, fetched_at)` indexed on `(symbol, timeframe, source, ts DESC)`.
   - `user_taxonomies(id, user_id, type, label, sort_order)`.
   - `user_activity_logs(id, user_id, event_type, pair, trade_id, metadata jsonb, created_at)` — behavioral telemetry for AI mistake detection.
   - `ai_conversations(id, user_id, title, category, created_at, updated_at)` & `ai_messages(id, conversation_id, user_id, role, content, attachments jsonb, ui_blocks jsonb, created_at)`.
2. **`002_rls_and_storage.sql`:** Strict RLS (`auth.uid() = user_id`) on all user tables; `instrument_catalog` readable by authenticated users; private `trade-media` storage bucket (`<= 5MB`, `PNG/JPEG/WEBP`).
3. **`003_immutability_trigger.sql`:** `BEFORE UPDATE OR DELETE` trigger on `trades` rejecting any mutation/deletion when `OLD.is_locked = TRUE` OR `(OLD.opened_at AT TIME ZONE user_tz)::DATE < (NOW() AT TIME ZONE user_tz)::DATE` (`ERRCODE 'P0001'`, `"Таърихи рӯзҳои гузашта тағйирнопазир аст"`), allowing only background vector/embedding backfill and overnight `OPEN → CLOSED` broker sync.
4. **`004_pgvector_rpc.sql`:** `match_similar_trades(...)` and `search_trade_notes_semantic(...)`.

---

## 5. UNIVERSAL KEYLESS MARKET SEARCH & CANDLE ENGINE

- **Universal Search (`GET /api/market/search?q=&category=`):**
  - Empty `q` → returns 60 featured defaults from `instrument_catalog`.
  - Non-empty `q` → parallel keyless search across local `instrument_catalog`, cached **Bybit V5 Linear Instruments** (`https://api.bybit.com/v5/market/instruments-info?category=linear&limit=1000`, refreshed every 6h), and **Yahoo Finance Search API** (`https://query1.finance.yahoo.com/v1/finance/search?q=...&quotesCount=20&newsCount=0`).
  - `POST /api/market/instruments/ensure` upserts any newly selected symbol into `instrument_catalog`.
- **Fast Cached Candles & Quotes (`GET /api/market/candles`, `GET /api/market/quote`):**
  - Tier 1: Local MT5 broker candles (`source = 'mt5:' + userId`) if present.
  - Tier 2: Persistent Supabase `candles_cache` (`< 20ms` historical load; refreshes tip every `15s–60s` by timeframe).
  - Tier 3: Keyless Bybit V5 Linear (`/v5/market/kline?category=linear`) or Yahoo Finance Chart (`/v8/finance/chart/...`, with deterministic `H4` aggregation).

---

## 6. QUANTITATIVE CHART SIMILARITY ENGINE (`/api/similarity`)

- 16-candle window ending at `opened_at` → 64 ATR-normalized features (`body`, `upperWick`, `lowerWick`, `stepReturn`) → L2-normalized → `pgvector` cosine top 15 → **DTW** shape refinement (`0.6 * cosine + 0.4 * dtw`) → top 5 matches (`1–99%`) with sparkline candles, PnL, R:R, mood, tags, session, and note preview.

---

## 7. COMPREHENSIVE AI ANALYST & MANDATORY HISTORY CHARTS (`/api/ai/chat`)

1. **7 Sandboxed Server Tools (Injected `userId`):**
   - `get_portfolio_stats(pair?, asset_class?, timeframe_days?)`
   - `query_trades_and_notes(query?, pair?, asset_class?, mood?, tag?, session?, direction?, outcome?, date_from?, date_to?, limit?)` (hybrid SQL + `pgvector` semantic search over `note_embedding`, bundling OHLCV candles)
   - `get_trade_with_chart(trade_id)`
   - `detect_behavioral_mistakes(pair?, days?)` (audits `trades` + `user_activity_logs` for revenge trading, rule-breaking `$` cost, emotional leaks, overtrading, and unlogged trades)
   - `assess_psychological_and_trade_risk(pair, planned_direction?, current_mood?, planned_tags?, current_session?)` (outputs structured `risk_card`)
   - `find_similar_chart_setups(pair, trade_id?, timeframe?)`
   - `get_day_breakdown(date_iso, pair?)`
2. **SSE Streaming & 5 Generative UI Blocks (`ui_blocks`):**
   - `stats_grid`, `inline_chart` (interactive candlestick chart with `ENTRY/EXIT/SL/TP` markers & tap-to-open-trade — **MANDATORY on every trade history/mistake query**), `trade_day_card`, `risk_card`, `similarity_cards`.
   - AI responds strictly in concise, objective Tajik (`tg`), never fabricating numbers, always citing real tool results.

---

## 8. NATIVE ANDROID SPECIFICATION (`/apps/android`)

- Kotlin `2.0+`, Jetpack Compose BOM, `minSdk = 26`, `targetSdk = 35`, Hilt DI, Room offline-first cache, `supabase-kt`, Ktor OkHttp SSE client, Coil 3.
- Full parity: 60 featured defaults + universal live search popover, custom in-app flat selectors (zero native Android spinners), hairline-separated note card blocks with horizontal `LazyRow` strips + borderless `+` at far right, 120Hz `AnchoredDraggable` + `VelocityTracker` drawers, `< 6dp` & `< 300ms` discrete tap-only chart inspection via bundled Lightweight Charts WebView bridge, native Compose `Canvas` candlestick `inline_chart` renderer inside AI Chat, behavioral telemetry logger, and step-by-step `BackHandler` with 2-second double-back AI guard.

---

## 9. SECURITY & `.env.example` (ZERO MARKET API KEYS)

```env
# Supabase
NEXT_PUBLIC_SUPABASE_URL=
NEXT_PUBLIC_SUPABASE_ANON_KEY=
SUPABASE_SERVICE_ROLE_KEY=

# AI Provider (Server-Only — Collected at Phase 7 Gate)
AI_PROVIDER=openai_compatible
AI_API_KEY=
AI_API_BASE_URL=
AI_MODEL_NAME=
EMBEDDING_API_KEY=
EMBEDDING_BASE_URL=
EMBEDDING_MODEL_NAME=text-embedding-3-small

# App
NEXT_PUBLIC_APP_URL=https://your-app.vercel.app
```

- Verify Supabase JWT on every `/api/*` route (except `/api/sync/mt5`, which verifies SHA-256 `sync_api_key_hash`). Validate all payloads with `Zod`. Never expose `SUPABASE_SERVICE_ROLE_KEY` or `AI_API_KEY` to client bundles or Android APK.

---

## 10. AUTONOMOUS PHASED EXECUTION PLAN (PHASES 0–8)

Execute **Phases 0 through 6** completely autonomously without asking the user anything. Pause ONLY at **Phase 7** to collect and verify `AI_API_KEY` before running **Phase 8** live production deploy.

1. **Phase 0 — Autonomous Cloud & Repo Provisioning:** Init git, create private GitHub repo (`gh repo create`), create & link Supabase project (`supabase projects create`), create & link Vercel project (`vercel link --yes`).
2. **Phase 1 — Supabase Database, 60-Default Catalog, Telemetry, RLS & Immutability:** Write and push all 4 SQL migrations (`supabase db push`) + verify immutability trigger.
3. **Phase 2 — Shared Universal Math, Manual Balance & Similarity Engine:** Build `packages/shared-types` + 100% passing Vitest unit tests across crypto perps, stocks, index futures, metals, oil, and forex.
4. **Phase 3 — Vercel Production API, Universal Search, Keyless Feeds & Behavioral AI Engine:** Build all `/api/*` endpoints + `scripts/verify-credentials.ts` + pass `tsc --noEmit` and API tests.
5. **Phase 4 — Elevated Production Next.js 15 Web Frontend:** Build modular, bug-free Next.js 15 frontend inspired by `reference-prototype.html` + pass `next build`.
6. **Phase 5 — Optional MT5 Auto-Sync Workers:** Build `/services/mt5-sync/mt5_watcher.py` and `JournalSync.mq5` + pass Python lint & dry-run check.
7. **Phase 6 — Native Android App (Kotlin + Jetpack Compose):** Build `/apps/android` with full feature/visual parity + pass `./gradlew testDebugUnitTest assembleDebug`.
8. **Phase 7 — PRE-DEPLOY SECURE CREDENTIAL GATE (ASK USER HERE):** Present ONE clean Tajik block asking ONLY for `AI_API_KEY` (plus optional custom base URL/model). Run `npx tsx scripts/verify-credentials.ts` to verify live AI + Bybit Linear + Yahoo Search/Chart feeds and display results.
9. **Phase 8 — Final Production Deploy & Handoff:** Inject verified secrets into Vercel (`vercel env add ... production`), push to GitHub, deploy `vercel --prod`, verify live health check, and output a concise Tajik handoff report with live Vercel URL, GitHub URL, Supabase Dashboard URL, and Android APK path.