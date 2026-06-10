/**
 * Domain enums — TypeScript mirrors of Java domain enums.
 *
 * IMPORTANT: Every value here must match:
 *   1. The Java enum in domain/ (Phase 4)
 *   2. The SQL CHECK constraint in the Flyway migration (Phase 3)
 *
 * If you add a value here without adding it to both above,
 * the backend will reject it with a 400 Bad Request.
 */

// ── Matches RunStatus.java + V3__create_run.sql CHECK ──────────────────
export type RunStatus =
  | 'SCHEDULED'
  | 'ENTRY_IN_PROGRESS'
  | 'AWAITING_ENTRY'
  | 'ACTIVE'
  | 'SQUARING_OFF'
  | 'COMPLETED'
  | 'RECOVERY_PENDING'
  | 'DEGRADED'
  | 'MANUAL_INTERVENTION_REQUIRED'

// ── Matches LegStatus.java + V5__create_leg.sql CHECK ──────────────────
export type LegStatus =
  | 'PENDING'
  | 'ENTRY_ORDERED'
  | 'ACTIVE'
  | 'EXIT_ORDERED'
  | 'CLOSED'
  | 'FAILED'

// ── Matches BrokerOrderStatus.java + V6__create_broker_order.sql CHECK ──
export type BrokerOrderStatus =
  | 'PENDING_PLACEMENT'
  | 'OPEN'
  | 'COMPLETE'
  | 'CANCELLED'
  | 'REJECTED'
  | 'PARTIAL'
  | 'PLACEMENT_FAILED'

// ── Matches OptionType.java + V5 CHECK ──────────────────────────────────
export type OptionType = 'CE' | 'PE'

// ── Matches TransactionSide.java + V5/V6 CHECK ──────────────────────────
export type TransactionSide = 'BUY' | 'SELL'

// ── Matches OrderType.java + V6 CHECK ───────────────────────────────────
export type OrderType = 'MARKET' | 'LIMIT' | 'SL' | 'SL_M'

// ── Matches ProductType.java + V6 CHECK ─────────────────────────────────
export type ProductType = 'MIS' | 'NRML' | 'CNC'

// ── Matches BrokerName.java + V2 CHECK ──────────────────────────────────
export type BrokerName = 'ZERODHA'

// ── Matches StrategyType.java + StrategyNames.java (runtime registry) ────
export type StrategyType = 'PHASE_SPREAD'

/** Canonical names stored in run.strategy_name — must match StrategyNames.java */
export const RUN_STRATEGY_NAME = {
  PHASE_SPREAD: 'PHASE_SPREAD',
  SHORT_STRADDLE: 'ShortStraddle',
} as const

export type RunStrategyName = typeof RUN_STRATEGY_NAME[keyof typeof RUN_STRATEGY_NAME]

// ── Matches java.time.DayOfWeek (strategy config) ──────────────────────
export type DayOfWeek =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY'

export const DAY_OF_WEEK_VALUES: DayOfWeek[] = [
  'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY',
]

// ── Helper sets for runtime checks (replaces enum .values()) ────────────
export const RUN_STATUS_VALUES: RunStatus[] = [
  'SCHEDULED', 'ENTRY_IN_PROGRESS', 'AWAITING_ENTRY', 'ACTIVE', 'SQUARING_OFF', 'COMPLETED',
  'RECOVERY_PENDING', 'DEGRADED', 'MANUAL_INTERVENTION_REQUIRED',
]

export const LEG_STATUS_VALUES: LegStatus[] = [
  'PENDING', 'ENTRY_ORDERED', 'ACTIVE', 'EXIT_ORDERED', 'CLOSED', 'FAILED',
]

// ── Domain helpers ───────────────────────────────────────────────────────

export function isRunActive(status: RunStatus): boolean {
  return status === 'ACTIVE'
}

export function isRunTerminal(status: RunStatus): boolean {
  return status === 'COMPLETED'
}

export function isRunFailureState(status: RunStatus): boolean {
  return status === 'RECOVERY_PENDING' || status === 'DEGRADED' || status === 'MANUAL_INTERVENTION_REQUIRED'
}

export function isRunOperational(status: RunStatus): boolean {
  return status === 'SCHEDULED' || status === 'ENTRY_IN_PROGRESS' || status === 'AWAITING_ENTRY' || status === 'ACTIVE' || status === 'SQUARING_OFF'
}

export function isLegOpen(status: LegStatus): boolean {
  return status === 'ACTIVE' || status === 'EXIT_ORDERED'
}
