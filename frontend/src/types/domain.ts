/**
 * Domain entity interfaces — TypeScript shapes for REST API responses.
 *
 * These mirror the JPA entity fields that will be exposed via REST DTOs.
 * Column names follow the camelCase convention Spring's Jackson uses
 * when serialising snake_case database columns.
 *
 * All monetary values are strings in JSON (BigDecimal serialised as string)
 * to avoid floating-point precision loss in JavaScript.
 * Use parseFloat() only for display — never for arithmetic.
 */

import type {
  RunStatus, LegStatus, BrokerOrderStatus,
  OptionType, TransactionSide, OrderType, ProductType,
  StrategyType, DayOfWeek,
} from './enums'

// ── Broker session status (GET /v1/broker/session) ─────────────────────
export interface BrokerSessionStatus {
  connected: boolean
  brokerAccountId: string | null
  expiryTime: string | null   // ISO-8601 timestamp
}

/** Saved Kite API credentials (GET /v1/broker/credentials). */
export interface BrokerCredentials {
  apiKey: string
  apiSecret: string
}

/** Server IP info (GET /v1/system/server-ip) — for Kite app whitelisting. */
export interface ServerIpInfo {
  publicIp: string | null
  localIps: string[]
}

// ── Auth (POST /v1/auth/signup | login) ──────────────────────────────
export interface AuthResponse {
  accessToken: string
  userId: string
  email: string
  displayName: string
}

// ── Create run (POST /v1/runs) ─────────────────────────────────────────
export interface CreateRunRequest {
  strategyName: string
  targetInstrument: string
  expiryDate: string       // "YYYY-MM-DD"
  maxLossLimit: number
  lotSize: number
  quantityPerLot: number
  margin: number
}

// ── Run ────────────────────────────────────────────────────────────────
/**
 * Core entity — one execution of a trading strategy.
 * Mirrors V3__create_run.sql columns.
 */
export interface Run {
  id: string
  strategyName: string
  targetInstrument: string   // e.g. "NIFTY"
  expiryDate: string         // ISO-8601 date "2024-06-13"
  status: RunStatus
  maxLossLimit: string       // NUMERIC serialised as string
  lotSize: number
  quantityPerLot: number
  margin: string | null      // NUMERIC serialised as string; null for legacy runs
  realisedPnl: string        // NUMERIC serialised as string
  unrealisedPnl: string
  totalCharges: string
  entryAt: string | null
  exitAt: string | null
  entrySpotPrice: string | null
  exitSpotPrice: string | null
  brokerSessionId: string | null
  failureReason: string | null
  recoveryAttempts: number
  version: number
  createdAt: string
  updatedAt: string
  createdBy: string
  // Computed by backend — included in snapshots, not stored
  legs?: Leg[]
  // Strategy config frozen onto the run at creation (PHASE_SPREAD only; null for legacy).
  configSnapshot?: PhaseSpreadConfig | null
}

// ── Leg ────────────────────────────────────────────────────────────────
/**
 * One side of a trade within a Run.
 * Mirrors V5__create_leg.sql columns.
 */
export interface Leg {
  id: string
  runId: string
  legNumber: number
  instrumentToken: number    // Kite instrument token (BIGINT → number in JS)
  tradingSymbol: string      // e.g. "NIFTY24JUN19000CE"
  exchange: string
  optionType: OptionType
  strikePrice: string        // NUMERIC serialised as string
  expiryDate: string
  side: TransactionSide
  quantity: number           // negative = short
  status: LegStatus
  entryOrderId: string | null
  entryPrice: string | null
  entryAt: string | null
  exitOrderId: string | null
  exitPrice: string | null
  exitAt: string | null
  legPnl: string | null
  createdAt: string
  updatedAt: string
  // Phase-spread pair linkage (null for legacy single-leg strategies).
  pairId?: string | null
  pairRole?: PairRole | null
}

// ── OptionPair (phase spread) ────────────────────────────────────────────
export type PairType = 'CE' | 'PE'
export type PairRole = 'SHORT' | 'LONG'
export type PairStatus = 'PENDING' | 'ACTIVE' | 'CLOSED' | 'FINAL_CLOSED'

/**
 * A CE or PE pair in a PHASE_SPREAD run — one short leg + one long hedge.
 * Mirrors OptionPairResponse.java. `phase` is 0-indexed (rolls of the opposite pair).
 */
export interface OptionPair {
  id: string
  pairType: PairType
  status: PairStatus
  phase: number
  shortLegId: string
  longLegId: string
  createdAt: string
  updatedAt: string
}

// ── BrokerOrder ────────────────────────────────────────────────────────
/**
 * An order placed with the broker.
 * Mirrors V6__create_broker_order.sql columns.
 */
export interface BrokerOrder {
  id: string
  runId: string
  legId: string
  brokerOrderId: string | null  // Kite order ID — null until placement succeeds
  orderType: OrderType
  productType: ProductType
  tradingSymbol: string
  exchange: string
  transactionType: TransactionSide
  quantity: number
  price: string | null
  triggerPrice: string | null
  averagePrice: string | null
  filledQuantity: number
  pendingQuantity: number
  cancelledQuantity: number
  orderStatus: BrokerOrderStatus
  isEntryOrder: boolean
  isExitOrder: boolean
  statusMessage: string | null
  placedAt: string | null
  brokerTimestamp: string | null
  filledAt: string | null
  createdAt: string
  updatedAt: string
}

// ── AuditEvent ─────────────────────────────────────────────────────────
export interface AuditEvent {
  id: string
  runId: string | null
  eventType: string
  severity: 'DEBUG' | 'INFO' | 'WARN' | 'ERROR' | 'CRITICAL'
  message: string
  eventData: string | null   // JSON string
  source: string
  occurredAt: string
}

// ── RunState (state transition history) ────────────────────────────────
export interface RunState {
  id: string
  runId: string
  fromStatus: RunStatus | null
  toStatus: RunStatus
  transitionedAt: string
  triggerSource: string
  contextNote: string | null
  pnlAtTransition: string | null
}

// ── WebSocket Snapshot types ────────────────────────────────────────────
/**
 * Snapshot types pushed over STOMP WebSocket.
 * These are computed by the backend at 500ms intervals.
 * They are NOT REST response types — they are push-only.
 */

export interface RunSnapshot {
  runId: string
  status: RunStatus
  realisedPnl: number       // number for display calculation
  unrealisedPnl: number
  totalPnl: number
  legs: LegSnapshot[]
  lastUpdatedAt: string
}

export interface LegSnapshot {
  legId: string
  tradingSymbol: string
  optionType: OptionType
  strikePrice: number
  side: TransactionSide
  quantity: number
  entryPrice: number | null
  ltp: number | null         // Last traded price from QuoteCache
  legPnl: number | null
  status: LegStatus
}

export interface IndexQuoteSnapshot {
  label: string
  tradingSymbol: string
  ltp: number | null
  receivedAt: string | null
}

export interface DashboardSnapshot {
  totalRealisedPnl: number
  totalUnrealisedPnl: number
  totalPnl: number
  activeRunCount: number
  totalRunCount: number
  brokerConnected: boolean
  marketDataConnected: boolean
  lastReconciliationAt: string | null
  runs: RunSnapshot[]
  indices: IndexQuoteSnapshot[]
  generatedAt: string
}

// ── Strategy configuration (GET/PUT /v1/strategies/{strategyType}/config) ─
/**
 * PHASE_SPREAD strategy configuration — mirrors PhaseSpreadConfigResponse.java.
 * Monetary stoplossAmount is serialised as a JSON number by Jackson.
 */
export interface PhaseSpreadConfig {
  targetPremium: number
  premiumTolerance: number
  hedgeDistance: number
  maxAdjustments: number
  stoplossAmount: number
  /** Optional take-profit target (₹). Null/absent = disabled. */
  targetProfitAmount?: number | null
  entryDay: DayOfWeek
  entryTime: string       // "HH:mm" — LocalTime serialised by Jackson
  exitDay: DayOfWeek
  exitTime: string
  triggers: [number, number, number, number]
  finalTrigger: number
}

export type PhaseSpreadConfigRequest = PhaseSpreadConfig

export interface StrategyConfigParams {
  strategyType: StrategyType
}

// ── Reconciliation (GET /v1/runs/{id}/reconciliation) ───────────────────
export type ReconciliationOutcome = 'MATCHED' | 'MISMATCH' | 'UNKNOWN'

export interface MismatchResponse {
  type: string
  description: string
  legId: string | null
  brokerOrderId: string | null
}

export interface ReconciliationStatusResponse {
  status: ReconciliationOutcome
  comparedAt: string
  mismatches: MismatchResponse[]
}

export type RecoveryAction = 'SYNC_MISSING' | 'SQUARE_OFF' | 'FORCE_COMPLETE'

// ── REST request/response wrappers ─────────────────────────────────────
export interface NearestExpiryResponse {
  instrument: string
  expiryDate: string    // "YYYY-MM-DD"
  daysToExpiry: number
}

export interface ApiError {
  type: string
  title: string
  status: number
  detail: string
  timestamp: string
}

export interface PageResponse<T> {
  content: T[]
  totalElements: number
  totalPages: number
  size: number
  number: number
}
