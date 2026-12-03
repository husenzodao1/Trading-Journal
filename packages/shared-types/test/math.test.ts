import { describe, it, expect } from 'vitest';
import {
  computeMargin, computeGrossPnl, computeNetPnl, computeRR, classifySession, currentBalance,
  disciplineScore, portfolioStats, FEATURED_INSTRUMENTS, FEATURED_BY_SYMBOL, instrumentFromYahoo, instrumentFromOkxSpot, isSpotClass,
  instrumentFromOkx, isOkxLinearUsdt, decimalsFromTick, okxInstId, TradeCreateSchema, type TradeMathInput,
} from '../src';

const inst = (s: string) => FEATURED_BY_SYMBOL.get(s)!;
const base = (s: string, o: Partial<TradeMathInput>): TradeMathInput => ({
  symbol: s, asset_class: inst(s)?.asset_class ?? 'stock', contract_size: inst(s)?.contract_size ?? 1,
  direction: 'BUY', entry: 0, lot: 1, leverage: 100, ...o,
});

describe('каталоги 60 асбоб', () => {
  it('аниқ 60 пешфарз: 30 крипто, 20 форекс, 10 металл/индекс', () => {
    expect(FEATURED_INSTRUMENTS).toHaveLength(60);
    expect(FEATURED_INSTRUMENTS.filter((i) => i.asset_class === 'crypto_perp')).toHaveLength(30);
    expect(FEATURED_INSTRUMENTS.filter((i) => i.asset_class === 'forex')).toHaveLength(20);
    expect(new Set(FEATURED_INSTRUMENTS.map((i) => i.symbol)).size).toBe(60);
  });
  it('андозаи контрактҳо мувофиқи SRS', () => {
    expect(inst('XAUUSD').contract_size).toBe(100);
    expect(inst('XAGUSD').contract_size).toBe(5000);
    expect(inst('USOIL').contract_size).toBe(1000);
    expect(inst('NATGAS').contract_size).toBe(10000);
    expect(inst('US30').contract_size).toBe(1);
    expect(inst('EURUSD').contract_size).toBe(100000);
    expect(inst('USDJPY').decimals).toBe(3);
  });
});

describe('крипто perp (BTCUSDT)', () => {
  const t = base('BTCUSDT', { entry: 94200, exit: 95450, sl: 93650, lot: 0.5, leverage: 100 });
  it('маржа', () => expect(computeMargin(t)).toBe(471));
  it('PnL', () => expect(computeGrossPnl(t)).toBe(625));
  it('SELL PnL манфӣ ҳангоми боло рафтан', () => expect(computeGrossPnl({ ...t, direction: 'SELL' })).toBe(-625));
  it('R:R', () => expect(computeRR(t)).toBe(2.27));
});

describe('тилло XAUUSD', () => {
  const t = base('XAUUSD', { entry: 2642.5, exit: 2651, sl: 2639.5, lot: 0.6, leverage: 500 });
  it('PnL = 8.5 × 0.6 × 100', () => expect(computeGrossPnl(t)).toBe(510));
  it('маржа', () => expect(computeMargin(t)).toBe(317.1));
  it('R:R', () => expect(computeRR(t)).toBe(2.83));
});

describe('нафт USOIL ва индекс US30', () => {
  it('USOIL 1 лот × 1000 баррел', () => expect(computeGrossPnl(base('USOIL', { entry: 70, exit: 71.25, lot: 1 }))).toBe(1250));
  it('US30 SELL', () => expect(computeGrossPnl(base('US30', { direction: 'SELL', entry: 44880, exit: 44620, lot: 2 }))).toBe(520));
});

describe('стокҳо (NVDA)', () => {
  const t: TradeMathInput = { symbol: 'NVDA', asset_class: 'stock', contract_size: 1, direction: 'BUY', entry: 120, exit: 126, sl: 117, lot: 10, leverage: 5 };
  it('PnL', () => expect(computeGrossPnl(t)).toBe(60));
  it('маржа', () => expect(computeMargin(t)).toBe(240));
  it('NetPnl бо комиссия ва своп', () => expect(computeNetPnl({ ...t, commission: 2, swap: -0.5 })).toBe(57.5));
});

describe('форекс', () => {
  it('EURUSD — квота USD', () => {
    const t = base('EURUSD', { entry: 1.0532, exit: 1.0574, sl: 1.0517, lot: 1, leverage: 500 });
    expect(computeGrossPnl(t)).toBe(420);
    expect(computeMargin(t)).toBe(210.64);
    expect(computeRR(t)).toBe(2.8);
  });
  it('USDJPY — асос USD: маржа = лот×100000/плечо, PnL ÷ exit', () => {
    const t = base('USDJPY', { entry: 150, exit: 151, lot: 1, leverage: 100 });
    expect(computeMargin(t)).toBe(1000);
    expect(computeGrossPnl(t)).toBe(662.25);
  });
  it('EURGBP бо қурби GBP→USD', () => {
    const t = base('EURGBP', { entry: 0.85, exit: 0.852, lot: 1, quoteUsdRate: 1.25 });
    expect(computeGrossPnl(t)).toBe(250);
  });
});

describe('сессия, баланс, интизом', () => {
  it('сессияҳо', () => {
    expect(classifySession('2026-11-30T03:00:00Z')).toBe('Asia');
    expect(classifySession('2026-11-30T23:30:00Z')).toBe('Asia');
    expect(classifySession('2026-11-30T08:00:00Z')).toBe('London');
    expect(classifySession('2026-11-30T12:59:00Z')).toBe('London');
    expect(classifySession('2026-11-30T13:00:00Z')).toBe('NewYork');
    expect(classifySession('2026-11-30T21:59:00Z')).toBe('NewYork');
    expect(classifySession('2026-11-30T22:00:00Z')).toBe('Asia');
  });
  it('баланси дастӣ', () => expect(currentBalance(10000, [510, -144, 460])).toBe(10826));
  it('интизом', () => expect(disciplineScore(['a', 'b', 'c'], ['a', 'b', 'c', 'd'])).toBe(75));
  it('RR бе SL = 0', () => expect(computeRR({ direction: 'BUY', entry: 1, exit: 2, sl: null })).toBe(0));
});

describe('омор', () => {
  it('просадка ва Profit Factor', () => {
    const s = portfolioStats([
      { pnl: 500, rr: 2, opened_at: '2026-11-01' },
      { pnl: -300, rr: -1, opened_at: '2026-11-02' },
      { pnl: -200, rr: -1, opened_at: '2026-11-03' },
      { pnl: 400, rr: 2, opened_at: '2026-11-04' },
    ], 10000);
    expect(s.netPnl).toBe(400);
    expect(s.winRate).toBe(50);
    expect(s.profitFactor).toBe(1.8);
    expect(s.maxDrawdown).toBe(500);
  });
});

describe('ҳалкунандаи динамикӣ', () => {
  it('Yahoo EQUITY → stock', () => expect(instrumentFromYahoo({ symbol: 'AAPL', quoteType: 'EQUITY', shortname: 'Apple' })?.asset_class).toBe('stock'));
  it('Yahoo spot crypto рад', () => expect(instrumentFromYahoo({ symbol: 'BTC-USD', quoteType: 'CRYPTOCURRENCY' })).toBeNull());
  it('Yahoo GC=F → commodity future (XAUUSD is now OKX)', () => expect(instrumentFromYahoo({ symbol: 'GC=F', quoteType: 'FUTURE' })?.asset_class).toBe('commodity_future'));
  it('OKX spot → crypto_spot', () => { const i = instrumentFromOkxSpot({ instId: 'BTC-USDT', tickSz: '0.1' }); expect([i.symbol, i.asset_class, i.provider, i.decimals]).toEqual(['BTC-USDT', 'crypto_spot', 'okx_spot', 1]); });
  it('isSpotClass', () => expect([isSpotClass('crypto_spot'), isSpotClass('stock'), isSpotClass('crypto_perp'), isSpotClass('commodity_future')]).toEqual([true, true, false, false]));
  it('Yahoo ES=F → индекс', () => expect(instrumentFromYahoo({ symbol: 'RTY=F', quoteType: 'FUTURE' })?.asset_class).toBe('index_future'));
  it('Yahoo CURRENCY → forex JPY 3 рақам', () => expect(instrumentFromYahoo({ symbol: 'NZDJPY=X', quoteType: 'CURRENCY' })?.decimals).toBe(3));
  it('OKX tickSz → decimals ва instId', () => {
    expect(okxInstId('BTCUSDT')).toBe('BTC-USDT-SWAP');
    expect(FEATURED_BY_SYMBOL.get('ETHUSDT')!.upstream_symbol).toBe('ETH-USDT-SWAP');
    expect(instrumentFromOkx({ instId: 'BTC-USDT-SWAP' }).symbol).toBe('BTCUSDT');
    expect(isOkxLinearUsdt({ instId: 'BTC-USD-SWAP', settleCcy: 'BTC', ctType: 'inverse' })).toBe(false);
    expect(isOkxLinearUsdt({ instId: 'PEPE-USDT-SWAP', settleCcy: 'USDT', ctType: 'linear', state: 'live' })).toBe(true);
    expect(decimalsFromTick('0.0001')).toBe(4);
    expect(decimalsFromTick('0.10')).toBe(1);
    expect(decimalsFromTick('1')).toBe(0);
    expect(instrumentFromOkx({ instId: 'PEPE-USDT-SWAP', tickSz: '0.0000001' }).decimals).toBe(7);
    expect(instrumentFromOkx({ instId: 'PEPE-USDT-SWAP' }).symbol).toBe('PEPEUSDT');
  });
});

describe('Zod', () => {
  it('савдои дуруст', () => {
    const r = TradeCreateSchema.safeParse({ pair: 'XAUUSD', direction: 'BUY', entry_price: '2650', lot: 0.5, leverage: 500, opened_at: '2026-11-30T10:00:00Z' });
    expect(r.success).toBe(true);
  });
  it('лоти манфӣ рад', () => {
    expect(TradeCreateSchema.safeParse({ pair: 'XAUUSD', direction: 'BUY', entry_price: 1, lot: -1, leverage: 1, opened_at: '2026-11-30T10:00:00Z' }).success).toBe(false);
  });
});
