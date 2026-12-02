import { describe, expect, it } from 'vitest';
import { evaluate } from '@/lib/sweep';

const c = (time: number, low: number, high: number) => ({ time, open: low, high, low, close: high });

describe('sweep.evaluate', () => {
  it('closes BUY at SL when low touches SL', () => {
    const r = evaluate({ direction: 'BUY', status: 'OPEN', entry: 100, sl: 95, tp: 110 }, [c(1, 98, 101), c(2, 94.9, 99)]);
    expect(r).toMatchObject({ status: 'CLOSED', reason: 'sl', exit: 95, closedAt: 2 });
  });
  it('closes SELL at TP', () => {
    const r = evaluate({ direction: 'SELL', status: 'OPEN', entry: 100, sl: 105, tp: 90 }, [c(1, 95, 101), c(2, 89, 96)]);
    expect(r).toMatchObject({ status: 'CLOSED', reason: 'tp', exit: 90 });
  });
  it('prefers SL when both are inside one candle (conservative)', () => {
    const r = evaluate({ direction: 'BUY', status: 'OPEN', entry: 100, sl: 95, tp: 105 }, [c(1, 94, 106)]);
    expect(r.reason).toBe('sl');
  });
  it('fills a limit order, then checks SL/TP from the next candle', () => {
    const r = evaluate({ direction: 'BUY', status: 'PENDING', entry: 97, sl: 92, tp: 104 }, [c(1, 99, 101), c(2, 96, 99), c(3, 98, 105)]);
    expect(r).toMatchObject({ status: 'CLOSED', filledAt: 2, reason: 'tp', exit: 104, closedAt: 3 });
  });
  it('keeps waiting when nothing is touched', () => {
    expect(evaluate({ direction: 'BUY', status: 'PENDING', entry: 90, sl: 85, tp: 99 }, [c(1, 95, 101)])).toMatchObject({ status: 'PENDING', filledAt: null });
    expect(evaluate({ direction: 'BUY', status: 'OPEN', entry: 100, sl: 95, tp: 110 }, [c(1, 96, 108)])).toMatchObject({ status: 'OPEN', reason: null });
  });
});
