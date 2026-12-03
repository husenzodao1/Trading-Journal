/** Zod схемаҳо барои ҳамаи API-ҳо (веб, Android, MT5) */
import { z } from 'zod';
import { TIMEFRAMES } from './timeframes';

const num = z.coerce.number().finite();
// null / '' / 0 → null (a price of 0 is never real). Order matters: coerce(null) would give 0.
const optNum = z.preprocess((v) => (v === '' || v == null || Number(v) === 0 ? null : v), z.union([z.null(), z.coerce.number().finite().positive()])).optional();

export const SymbolSchema = z.string().trim().min(1).max(40).regex(/^[A-Za-z0-9.^=_\-]+$/);

export const TradeCreateSchema = z.object({
  pair: SymbolSchema,
  direction: z.enum(['BUY', 'SELL']),
  timeframe: z.enum(TIMEFRAMES).default('M15'),
  entry_price: num.positive().optional(), // холӣ → нархи ҷории бозор
  exit_price: optNum,
  sl: optNum,
  tp: optNum,
  lot: num.positive().max(1_000_000),
  leverage: z.coerce.number().int().positive().max(10000),
  commission: num.default(0),
  swap: num.default(0),
  status: z.enum(['OPEN', 'CLOSED', 'PENDING']).default('CLOSED'),
  /** market — сразу по рынку; limit — отложенный ордер по entry_price */
  order_type: z.enum(['market', 'limit']).default('market'),
  opened_at: z.string().datetime({ offset: true }),
  closed_at: z.string().datetime({ offset: true }).nullable().optional(),
  note: z.string().max(10000).default(''),
  mood: z.string().max(60).nullable().optional(),
  tags: z.array(z.string().max(40)).max(30).default([]),
  discipline_rules: z.array(z.object({ label: z.string().max(80), checked: z.boolean() })).max(30).default([]),
  screenshot_paths: z.array(z.string().max(300)).max(10).default([]),
});
export type TradeCreate = z.infer<typeof TradeCreateSchema>;

export const TradeUpdateSchema = TradeCreateSchema.partial().extend({ is_locked: z.boolean().optional() });
export type TradeUpdate = z.infer<typeof TradeUpdateSchema>;

export const ProfileUpdateSchema = z.object({
  manual_balance: num.min(0).max(1e12).optional(),
  daily_loss_limit_pct: num.min(0.1).max(100).optional(),
  default_leverage: z.coerce.number().int().positive().max(10000).optional(),
  default_pair: SymbolSchema.optional(),
  pinned_symbols: z.array(SymbolSchema).max(50).optional(),
  timezone: z.string().max(60).optional(),
});

export const TaxonomySchema = z.object({ type: z.enum(['tag', 'mood', 'rule']), label: z.string().trim().min(1).max(60) });

export const TelemetrySchema = z.object({
  events: z.array(z.object({
    event_type: z.string().min(1).max(60),
    pair: z.string().max(40).nullable().optional(),
    trade_id: z.string().uuid().nullable().optional(),
    metadata: z.record(z.unknown()).default({}),
    created_at: z.string().datetime({ offset: true }).optional(),
  })).min(1).max(100),
});

export const EnsureInstrumentSchema = z.object({
  symbol: SymbolSchema,
  display_name: z.string().max(120),
  asset_class: z.enum(['crypto_perp', 'crypto_spot', 'forex', 'stock', 'index_future', 'commodity_future']),
  provider: z.enum(['okx_swap', 'okx_spot', 'yahoo', 'mt5']),
  upstream_symbol: z.string().max(40),
  contract_size: num.positive(),
  decimals: z.coerce.number().int().min(0).max(10),
});

export const AIChatSchema = z.object({
  conversation_id: z.string().uuid().nullable().optional(),
  message: z.string().max(8000).default(''),
  attachments: z.array(z.object({
    name: z.string().max(200),
    mime: z.string().max(100),
    data_url: z.string().max(7_000_000).optional(),
    text: z.string().max(200_000).optional(),
  })).max(5).default([]),
  context: z.object({ pair: z.string().max(40).optional(), trade_id: z.string().uuid().optional(), view: z.string().max(30).optional(), lang: z.enum(['tg', 'ru', 'en']).optional() }).default({}),
});

export const Mt5SyncSchema = z.object({
  account: z.string().max(60).optional(),
  trades: z.array(z.object({
    ticket: z.string().max(60),
    symbol: z.string().max(40),
    direction: z.enum(['BUY', 'SELL']),
    lot: num.positive(),
    entry_price: num.positive(),
    exit_price: optNum,
    sl: optNum,
    tp: optNum,
    commission: num.default(0),
    swap: num.default(0),
    profit: optNum,
    opened_at: z.string(),
    closed_at: z.string().nullable().optional(),
    status: z.enum(['OPEN', 'CLOSED']),
    contract_size: num.positive().optional(),
    digits: z.coerce.number().int().min(0).max(10).optional(),
    leverage: z.coerce.number().int().positive().optional(),
  })).max(500).default([]),
  candles: z.array(z.object({
    symbol: z.string().max(40),
    timeframe: z.enum(TIMEFRAMES),
    bars: z.array(z.tuple([z.number(), z.number(), z.number(), z.number(), z.number(), z.number()])).max(5000),
  })).max(20).default([]),
});

export const OffloadConfirmSchema = z.object({
  items: z.array(z.object({ id: z.string().uuid(), checksum: z.string().min(8).max(128) })).min(1).max(500),
  device: z.string().max(80).optional(),
});
