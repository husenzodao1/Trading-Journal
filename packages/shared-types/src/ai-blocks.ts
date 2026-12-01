/** Блокҳои Generative UI барои ҷавобҳои AI (веб ва Android якхела) */
import type { Candle } from './similarity';

export interface TradeMarker { id: string; direction: 'BUY' | 'SELL'; entry: number; exit: number | null; sl: number | null; tp: number | null; opened_at: number; closed_at: number | null; pnl: number }

export type UIBlock =
  | { type: 'stats_grid'; title?: string; items: Array<{ label: string; value: string; tone?: 'pos' | 'neg' | 'neutral' }> }
  | { type: 'inline_chart'; symbol: string; timeframe: string; decimals: number; candles: Candle[]; trade: TradeMarker; candles_pruned?: boolean }
  | { type: 'trade_day_card'; date: string; pnl: number; count: number; trades: Array<{ id: string; pair: string; direction: 'BUY' | 'SELL'; time: string; pnl: number; rr: number; mood?: string | null }> }
  | { type: 'risk_card'; level: 'low' | 'medium' | 'high'; score: number; title: string; reasons: string[]; suggestion: string }
  | { type: 'similarity_cards'; base_trade_id?: string; items: Array<{ id: string; pair: string; direction: 'BUY' | 'SELL'; score: number; pnl: number; rr: number; mood?: string | null; tags: string[]; session?: string; note: string; opened_at: string; sparkline: Candle[] }> };

export type SSEEvent =
  | { event: 'meta'; data: { conversation_id: string; title: string } }
  | { event: 'status'; data: { tool: string; label: string } }
  | { event: 'delta'; data: { text: string } }
  | { event: 'block'; data: UIBlock }
  | { event: 'done'; data: { message_id: string } }
  | { event: 'error'; data: { message: string } };
