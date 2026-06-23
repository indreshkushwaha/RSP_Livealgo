/**
 * runActivity — derives a human-readable activity feed (entry + rolls) for a run,
 * purely from its legs. No backend call, no core-logic dependency.
 *
 * Why legs are sufficient:
 *   Every generation of a phase-spread pair shares the same `pairId` + `pairRole`,
 *   with `legNumber` increasing per generation (the initial 4 legs are 1..4; each
 *   roll opens new legs with `max+1`). So within a pair/role, sorting by `legNumber`
 *   gives the generation timeline: generation 0 = initial entry, generation i>=1 =
 *   produced by the i-th roll (the previous generation was covered/closed).
 *
 * The phrasing here is intentionally message-like so it can later be mirrored
 * server-side to feed an OTP/notification adaptor.
 */

import type { Leg } from '@/types'
import { formatPrice } from '@/utils/format'

export interface ActivityEvent {
  id: string
  type: 'ENTRY' | 'ROLL'
  at: string // ISO timestamp
  pairType?: 'CE' | 'PE'
  title: string
  lines: string[]
}

/** "79000.00" → "79000" (strikes are whole numbers; drop the decimals for readability). */
function fmtStrike(strikePrice: string): string {
  const n = parseFloat(strikePrice)
  return isNaN(n) ? strikePrice : String(Math.round(n))
}

/** e.g. "SELL 79000 CE @ ₹50.00" */
function legLabel(leg: Leg): string {
  return `${leg.side} ${fmtStrike(leg.strikePrice)} ${leg.optionType} @ ${formatPrice(leg.entryPrice)}`
}

/** "covered 79000 CE @ ₹X → opened 78500 CE @ ₹Y" */
function rollLabel(prefix: string, covered: Leg, opened: Leg): string {
  return `${prefix}: covered ${fmtStrike(covered.strikePrice)} ${covered.optionType} @ ${formatPrice(covered.exitPrice)}`
    + ` → opened ${fmtStrike(opened.strikePrice)} ${opened.optionType} @ ${formatPrice(opened.entryPrice)}`
}

function byLegNumber(a: Leg, b: Leg): number {
  return a.legNumber - b.legNumber
}

/**
 * Build the activity feed for a run, newest-first.
 * Only filled openings produce events (an opening without an `entryAt` is still pending).
 */
export function buildRunActivity(legs: Leg[]): ActivityEvent[] {
  const events: ActivityEvent[] = []

  // ── Legacy / non-pair legs: one ENTRY per filled leg, no rolls. ──
  const legacyLegs = legs.filter((l) => !l.pairId)
  for (const leg of legacyLegs) {
    if (!leg.entryAt) continue
    events.push({
      id: `entry-${leg.id}`,
      type: 'ENTRY',
      at: leg.entryAt,
      pairType: leg.optionType,
      title: 'Entry',
      lines: [legLabel(leg)],
    })
  }

  // ── Phase-spread pairs: group by pairId, walk generations. ──
  const pairIds = Array.from(new Set(legs.filter((l) => l.pairId).map((l) => l.pairId as string)))
  for (const pairId of pairIds) {
    const pairLegs = legs.filter((l) => l.pairId === pairId)
    const shorts = pairLegs.filter((l) => l.pairRole === 'SHORT').sort(byLegNumber)
    const longs = pairLegs.filter((l) => l.pairRole === 'LONG').sort(byLegNumber)
    const pairType = (shorts[0] ?? longs[0])?.optionType

    const generations = Math.max(shorts.length, longs.length)
    for (let i = 0; i < generations; i++) {
      const short = shorts[i]
      const long = longs[i]

      if (i === 0) {
        // Initial entry of the pair — anchor on the short leg's fill.
        if (!short?.entryAt) continue
        const lines = [legLabel(short)]
        if (long?.entryAt) lines.push(`${legLabel(long)} (hedge)`)
        events.push({
          id: `entry-${short.id}`,
          type: 'ENTRY',
          at: short.entryAt,
          pairType,
          title: `Entry · ${pairType ?? ''} pair`.trim(),
          lines,
        })
        continue
      }

      // Roll generation: previous generation covered, this one opened.
      if (!short?.entryAt) continue // new short not filled yet → roll not complete
      const prevShort = shorts[i - 1]
      const prevLong = longs[i - 1]
      const lines: string[] = []
      if (prevShort) lines.push(rollLabel('Short', prevShort, short))
      if (prevLong && long) lines.push(rollLabel('Hedge', prevLong, long))
      events.push({
        id: `roll-${short.id}`,
        type: 'ROLL',
        at: short.entryAt,
        pairType,
        title: `Roll · ${pairType ?? ''} pair`.trim(),
        lines,
      })
    }
  }

  // Newest first.
  return events.sort((a, b) => new Date(b.at).getTime() - new Date(a.at).getTime())
}
