import { describe, it, expect } from 'vitest'
import { buildRunActivity } from './runActivity'
import type { Leg } from '@/types'

let seq = 0
function makeLeg(over: Partial<Leg>): Leg {
  seq += 1
  return {
    id: `leg-${seq}`,
    runId: 'run-1',
    legNumber: seq,
    instrumentToken: 1000 + seq,
    tradingSymbol: 'SENSEX',
    exchange: 'BFO',
    optionType: 'CE',
    strikePrice: '79000.00',
    expiryDate: '2026-06-12',
    side: 'SELL',
    quantity: 20,
    status: 'ACTIVE',
    entryOrderId: null,
    entryPrice: '50.00',
    entryAt: '2026-06-08T09:20:00Z',
    exitOrderId: null,
    exitPrice: null,
    exitAt: null,
    legPnl: null,
    createdAt: '2026-06-08T09:20:00Z',
    updatedAt: '2026-06-08T09:20:00Z',
    pairId: null,
    pairRole: null,
    ...over,
  }
}

describe('buildRunActivity', () => {
  it('(a) reports one ENTRY per pair and no rolls for a fresh 4-leg entry', () => {
    const legs: Leg[] = [
      makeLeg({ legNumber: 1, pairId: 'ce', pairRole: 'LONG', optionType: 'CE', side: 'BUY', strikePrice: '79300', entryPrice: '48' }),
      makeLeg({ legNumber: 2, pairId: 'pe', pairRole: 'LONG', optionType: 'PE', side: 'BUY', strikePrice: '78700', entryPrice: '47' }),
      makeLeg({ legNumber: 3, pairId: 'ce', pairRole: 'SHORT', optionType: 'CE', side: 'SELL', strikePrice: '79000', entryPrice: '50' }),
      makeLeg({ legNumber: 4, pairId: 'pe', pairRole: 'SHORT', optionType: 'PE', side: 'SELL', strikePrice: '79000', entryPrice: '51' }),
    ]

    const events = buildRunActivity(legs)

    expect(events.filter((e) => e.type === 'ENTRY')).toHaveLength(2)
    expect(events.filter((e) => e.type === 'ROLL')).toHaveLength(0)
    const ce = events.find((e) => e.pairType === 'CE')!
    expect(ce.title).toContain('Entry')
    expect(ce.lines[0]).toContain('SELL 79000 CE')
    expect(ce.lines[1]).toContain('BUY 79300 CE') // hedge
  })

  it('(b) reports a ROLL with covered → opened strikes after a PE roll', () => {
    const legs: Leg[] = [
      // CE pair (unchanged)
      makeLeg({ legNumber: 1, pairId: 'ce', pairRole: 'LONG', optionType: 'CE', side: 'BUY', strikePrice: '79300', entryPrice: '48' }),
      makeLeg({ legNumber: 3, pairId: 'ce', pairRole: 'SHORT', optionType: 'CE', side: 'SELL', strikePrice: '79000', entryPrice: '50' }),
      // PE pair gen 0 (covered by the roll)
      makeLeg({ legNumber: 2, pairId: 'pe', pairRole: 'LONG', optionType: 'PE', side: 'BUY', strikePrice: '78700', entryPrice: '47',
        status: 'CLOSED', exitPrice: '20', exitAt: '2026-06-08T10:00:00Z' }),
      makeLeg({ legNumber: 4, pairId: 'pe', pairRole: 'SHORT', optionType: 'PE', side: 'SELL', strikePrice: '79000', entryPrice: '51',
        status: 'CLOSED', exitPrice: '90', exitAt: '2026-06-08T10:00:00Z' }),
      // PE pair gen 1 (opened by the roll)
      makeLeg({ legNumber: 5, pairId: 'pe', pairRole: 'LONG', optionType: 'PE', side: 'BUY', strikePrice: '78200', entryPrice: '45',
        entryAt: '2026-06-08T10:00:05Z' }),
      makeLeg({ legNumber: 6, pairId: 'pe', pairRole: 'SHORT', optionType: 'PE', side: 'SELL', strikePrice: '78500', entryPrice: '52',
        entryAt: '2026-06-08T10:00:05Z' }),
    ]

    const events = buildRunActivity(legs)

    expect(events.filter((e) => e.type === 'ENTRY')).toHaveLength(2)
    const rolls = events.filter((e) => e.type === 'ROLL')
    expect(rolls).toHaveLength(1)
    const roll = rolls[0]
    expect(roll.pairType).toBe('PE')
    expect(roll.lines[0]).toContain('covered 79000 PE')
    expect(roll.lines[0]).toContain('opened 78500 PE')
    expect(roll.lines[1]).toContain('covered 78700 PE') // hedge cover
    expect(roll.lines[1]).toContain('opened 78200 PE')  // hedge open
    // Newest-first: the roll (10:00:05) precedes the entries (09:20).
    expect(events[0].type).toBe('ROLL')
  })

  it('(c) legacy legs with no pairId produce one ENTRY each, no rolls', () => {
    const legs: Leg[] = [
      makeLeg({ legNumber: 1, optionType: 'CE', side: 'SELL', strikePrice: '79000', entryPrice: '50' }),
      makeLeg({ legNumber: 2, optionType: 'PE', side: 'SELL', strikePrice: '79000', entryPrice: '51' }),
    ]

    const events = buildRunActivity(legs)

    expect(events).toHaveLength(2)
    expect(events.every((e) => e.type === 'ENTRY')).toBe(true)
  })

  it('(d) un-entered legs (no entryAt) produce no events', () => {
    const legs: Leg[] = [
      makeLeg({ legNumber: 1, pairId: 'ce', pairRole: 'SHORT', status: 'PENDING', entryPrice: null, entryAt: null }),
      makeLeg({ legNumber: 2, pairId: 'ce', pairRole: 'LONG', status: 'PENDING', entryPrice: null, entryAt: null }),
    ]

    expect(buildRunActivity(legs)).toHaveLength(0)
  })
})
