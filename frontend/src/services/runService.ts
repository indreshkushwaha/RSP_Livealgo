/**
 * Run service — pure API call functions (no React hooks, no store access).
 *
 * Design principle: Services are framework-agnostic.
 *   - No useQuery / useMutation here — that belongs in hooks/
 *   - No Zustand store reads/writes here — that belongs in hooks/
 *   - Just: function(params) → Promise<data>
 *
 * Why this separation?
 *   Services are independently unit-testable with just axios-mock-adapter.
 *   Hooks are tested with @testing-library/react.
 *   Mixing them makes both harder to test.
 */

import apiClient from './apiClient'
import type {
  Run, Leg, OptionPair, BrokerOrder, AuditEvent, RunState, PageResponse, CreateRunRequest,
  ReconciliationStatusResponse, RecoveryAction,
} from '@/types'

// ── Query parameter types ───────────────────────────────────────────────
export interface ListRunsParams {
  status?: string
  instrument?: string
  page?: number
  size?: number
}

// ── Run CRUD ────────────────────────────────────────────────────────────

/** Fetch all runs (paginated). */
export async function listRuns(params?: ListRunsParams): Promise<PageResponse<Run>> {
  const { data } = await apiClient.get<PageResponse<Run>>('/v1/runs', { params })
  return data
}

/** Fetch a single run by ID including its legs. */
export async function getRun(runId: string): Promise<Run> {
  const { data } = await apiClient.get<Run>(`/v1/runs/${runId}`)
  return data
}

/** Fetch all legs for a run. */
export async function getRunLegs(runId: string): Promise<Leg[]> {
  const { data } = await apiClient.get<Leg[]>(`/v1/runs/${runId}/legs`)
  return data
}

/** Fetch the phase-spread option pairs (CE/PE) for a run. Empty for legacy strategies. */
export async function getRunPairs(runId: string): Promise<OptionPair[]> {
  const { data } = await apiClient.get<OptionPair[]>(`/v1/runs/${runId}/pairs`)
  return data
}

/** Fetch all broker orders for a run. */
export async function getRunOrders(runId: string): Promise<BrokerOrder[]> {
  const { data } = await apiClient.get<BrokerOrder[]>(`/v1/runs/${runId}/orders`)
  return data
}

/** Fetch state transition history for a run. */
export async function getRunStateHistory(runId: string): Promise<RunState[]> {
  const { data } = await apiClient.get<RunState[]>(`/v1/runs/${runId}/states`)
  return data
}

/** Fetch audit events for a run. */
export async function getRunAuditEvents(runId: string): Promise<AuditEvent[]> {
  const { data } = await apiClient.get<AuditEvent[]>(`/v1/runs/${runId}/audit`)
  return data
}

// ── Run mutations ───────────────────────────────────────────────────────

/** Create a new run in AWAITING_ENTRY state. */
export async function createRun(request: CreateRunRequest): Promise<Run> {
  const { data } = await apiClient.post<Run>('/v1/runs', request)
  return data
}

/** Trigger manual square-off for a run. */
export async function squareOffRun(runId: string, body: { initiatedBy: string; reason: string }): Promise<Run> {
  const { data } = await apiClient.post<Run>(`/v1/runs/${runId}/square-off`, body)
  return data
}

/** Administratively mark a run as completed from any non-terminal state. */
export async function forceCompleteRun(
  runId: string,
  body: { initiatedBy: string; reason: string },
): Promise<Run> {
  const { data } = await apiClient.post<Run>(`/v1/runs/${runId}/force-complete`, body)
  return data
}

/** Last cached reconciliation result for recovery UI. */
export async function getReconciliationStatus(runId: string): Promise<ReconciliationStatusResponse> {
  const { data } = await apiClient.get<ReconciliationStatusResponse>(`/v1/runs/${runId}/reconciliation`)
  return data
}

/** User-initiated recovery while run is in a failure state. */
export async function recoverRun(
  runId: string,
  body: { action: RecoveryAction; initiatedBy: string; reason: string },
): Promise<Run> {
  const { data } = await apiClient.post<Run>(`/v1/runs/${runId}/recover`, body)
  return data
}

// ── System ──────────────────────────────────────────────────────────────

export async function ping(): Promise<{ status: string; timestamp: string }> {
  const { data } = await apiClient.get('/v1/system/ping')
  return data
}
