/**
 * Unit tests for utility functions.
 *
 * These are pure function tests — no React, no DOM, no network.
 * They run instantly and verify the formatting/logic layer.
 */

import { describe, it, expect } from 'vitest'
import { formatPnl, formatPrice, formatDateTime } from '@/utils/format'
import { isRunActive, isRunTerminal, isRunFailureState, isLegOpen } from '@/types/enums'
import { cn } from '@/utils/cn'

// ── formatPnl ─────────────────────────────────────────────────────────────
describe('formatPnl', () => {
  it('formats positive number with + sign and ₹', () => {
    expect(formatPnl(1234.56)).toBe('+₹1,234.56')
  })

  it('formats negative number with - sign and ₹', () => {
    expect(formatPnl(-500)).toBe('-₹500.00')
  })

  it('formats zero as neutral', () => {
    expect(formatPnl(0)).toBe('+₹0.00')
  })

  it('accepts string input (NUMERIC from Java BigDecimal)', () => {
    expect(formatPnl('1234.56')).toBe('+₹1,234.56')
  })

  it('returns — for null', () => {
    expect(formatPnl(null)).toBe('—')
  })

  it('returns — for undefined', () => {
    expect(formatPnl(undefined)).toBe('—')
  })
})

// ── formatPrice ───────────────────────────────────────────────────────────
describe('formatPrice', () => {
  it('formats price with ₹ prefix', () => {
    expect(formatPrice(150)).toBe('₹150.00')
  })

  it('returns — for null', () => {
    expect(formatPrice(null)).toBe('—')
  })
})

// ── cn ────────────────────────────────────────────────────────────────────
describe('cn', () => {
  it('merges class names', () => {
    expect(cn('px-4', 'py-2')).toBe('px-4 py-2')
  })

  it('handles conditional classes', () => {
    expect(cn('base', false && 'hidden', 'visible')).toBe('base visible')
  })

  it('deduplicates conflicting Tailwind classes (tailwind-merge)', () => {
    // tailwind-merge keeps the last px value
    expect(cn('px-4', 'px-2')).toBe('px-2')
  })
})

// ── Domain enum helpers ────────────────────────────────────────────────────
describe('RunStatus helpers', () => {
  it('isRunActive returns true only for ACTIVE', () => {
    expect(isRunActive('ACTIVE')).toBe(true)
    expect(isRunActive('AWAITING_ENTRY')).toBe(false)
    expect(isRunActive('COMPLETED')).toBe(false)
  })

  it('isRunTerminal returns true only for COMPLETED', () => {
    expect(isRunTerminal('COMPLETED')).toBe(true)
    expect(isRunTerminal('ACTIVE')).toBe(false)
    expect(isRunTerminal('DEGRADED')).toBe(false)
  })

  it('isRunFailureState returns true for all failure states', () => {
    expect(isRunFailureState('RECOVERY_PENDING')).toBe(true)
    expect(isRunFailureState('DEGRADED')).toBe(true)
    expect(isRunFailureState('MANUAL_INTERVENTION_REQUIRED')).toBe(true)
    expect(isRunFailureState('ACTIVE')).toBe(false)
  })
})

describe('LegStatus helpers', () => {
  it('isLegOpen returns true for ACTIVE and EXIT_ORDERED', () => {
    expect(isLegOpen('ACTIVE')).toBe(true)
    expect(isLegOpen('EXIT_ORDERED')).toBe(true)
    expect(isLegOpen('CLOSED')).toBe(false)
    expect(isLegOpen('PENDING')).toBe(false)
  })
})
