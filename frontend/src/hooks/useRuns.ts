/**
 * React Query hooks for Run data.
 *
 * Why hooks instead of calling services directly in components?
 *   1. Query key management — all run queries use the same key structure,
 *      so cache invalidation after a mutation hits the right queries.
 *   2. Loading/error state — components get isLoading, isError, data
 *      without any local useState.
 *   3. Background refetching — React Query re-fetches stale data
 *      automatically without the component knowing.
 *   4. Deduplication — two components using useRun(id) for the same ID
 *      make only ONE HTTP request.
 *
 * Query key convention:
 *   ['runs']                → all runs list
 *   ['runs', id]            → single run
 *   ['runs', id, 'legs']    → legs for a run
 *   ['runs', id, 'orders']  → orders for a run
 *   ['runs', id, 'states']  → state history
 *   ['runs', id, 'audit']   → audit events
 */

import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  listRuns, getRun, getRunLegs, getRunPairs, getRunOrders,
  getRunStateHistory, getRunAuditEvents, squareOffRun, forceCompleteRun, createRun,
  getReconciliationStatus, recoverRun,
  type ListRunsParams,
} from '@/services/runService'
import type { CreateRunRequest, RecoveryAction } from '@/types'

export interface ForceCompleteParams {
  runId: string
  initiatedBy: string
  reason: string
}

// ── Query keys (exported so tests and mutations can reference them) ──────
export const runQueryKeys = {
  all:        () => ['runs'] as const,
  list:       (params?: ListRunsParams) => ['runs', 'list', params] as const,
  detail:     (id: string) => ['runs', id] as const,
  legs:       (id: string) => ['runs', id, 'legs'] as const,
  pairs:      (id: string) => ['runs', id, 'pairs'] as const,
  orders:     (id: string) => ['runs', id, 'orders'] as const,
  states:     (id: string) => ['runs', id, 'states'] as const,
  audit:          (id: string) => ['runs', id, 'audit'] as const,
  reconciliation: (id: string) => ['runs', id, 'reconciliation'] as const,
} as const

// ── Queries ──────────────────────────────────────────────────────────────

/**
 * Fetch the paginated list of runs.
 * Refreshes every 30s — enough for the runs list.
 * Real-time P&L updates come via WebSocket, not this hook.
 */
export function useRuns(params?: ListRunsParams) {
  return useQuery({
    queryKey: runQueryKeys.list(params),
    queryFn: () => listRuns(params),
    staleTime: 30_000,
  })
}

/**
 * Fetch a single run's full details.
 * Used on the run detail page.
 */
export function useRun(runId: string) {
  return useQuery({
    queryKey: runQueryKeys.detail(runId),
    queryFn: () => getRun(runId),
    enabled: Boolean(runId),
    staleTime: 15_000,
  })
}

/** Fetch all legs for a run. */
export function useRunLegs(runId: string) {
  return useQuery({
    queryKey: runQueryKeys.legs(runId),
    queryFn: () => getRunLegs(runId),
    enabled: Boolean(runId),
    staleTime: 15_000,
  })
}

/** Fetch the phase-spread option pairs (CE/PE) for a run. Empty for legacy strategies. */
export function useRunPairs(runId: string) {
  return useQuery({
    queryKey: runQueryKeys.pairs(runId),
    queryFn: () => getRunPairs(runId),
    enabled: Boolean(runId),
    staleTime: 15_000,
  })
}

/** Fetch broker orders for a run. */
export function useRunOrders(runId: string) {
  return useQuery({
    queryKey: runQueryKeys.orders(runId),
    queryFn: () => getRunOrders(runId),
    enabled: Boolean(runId),
    staleTime: 15_000,
  })
}

/** Fetch state transition history for a run. */
export function useRunStateHistory(runId: string) {
  return useQuery({
    queryKey: runQueryKeys.states(runId),
    queryFn: () => getRunStateHistory(runId),
    enabled: Boolean(runId),
    staleTime: 60_000,  // State history changes infrequently
  })
}

/** Fetch audit events for a run. */
export function useRunAuditEvents(runId: string) {
  return useQuery({
    queryKey: runQueryKeys.audit(runId),
    queryFn: () => getRunAuditEvents(runId),
    enabled: Boolean(runId),
    staleTime: 30_000,
  })
}

/** Last reconciliation compare result — used by recovery banner. */
export function useReconciliationStatus(runId: string, enabled = true) {
  return useQuery({
    queryKey: runQueryKeys.reconciliation(runId),
    queryFn: () => getReconciliationStatus(runId),
    enabled: Boolean(runId) && enabled,
    staleTime: 15_000,
  })
}

// ── Mutations ────────────────────────────────────────────────────────────

/** Create a new trading run. */
export function useCreateRun() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (request: CreateRunRequest) => createRun(request),
    onSuccess: (createdRun) => {
      queryClient.setQueryData(runQueryKeys.detail(createdRun.id), createdRun)
      queryClient.invalidateQueries({ queryKey: runQueryKeys.all() })
    },
  })
}

/**
 * Manual square-off mutation.
 * On success: invalidates the run detail and runs list so they re-fetch
 * with the new SQUARING_OFF status.
 */
export function useSquareOffRun() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ runId, initiatedBy, reason }: ForceCompleteParams) =>
      squareOffRun(runId, { initiatedBy, reason }),
    onSuccess: (updatedRun) => {
      queryClient.setQueryData(runQueryKeys.detail(updatedRun.id), updatedRun)
      queryClient.invalidateQueries({ queryKey: runQueryKeys.all() })
    },
  })
}

/**
 * Manual force-complete mutation.
 * Marks the run COMPLETED without placing broker exit orders.
 */
export function useForceCompleteRun() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ runId, initiatedBy, reason }: ForceCompleteParams) =>
      forceCompleteRun(runId, { initiatedBy, reason }),
    onSuccess: (updatedRun) => {
      queryClient.invalidateQueries({ queryKey: runQueryKeys.all() })
      queryClient.invalidateQueries({ queryKey: runQueryKeys.detail(updatedRun.id) })
      queryClient.invalidateQueries({ queryKey: runQueryKeys.legs(updatedRun.id) })
      queryClient.invalidateQueries({ queryKey: runQueryKeys.reconciliation(updatedRun.id) })
    },
  })
}

export interface RecoverRunParams extends ForceCompleteParams {
  action: RecoveryAction
}

/** User-initiated recovery (sync missing, square off, or force complete). */
export function useRecoverRun() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ runId, action, initiatedBy, reason }: RecoverRunParams) =>
      recoverRun(runId, { action, initiatedBy, reason }),
    onSuccess: (updatedRun) => {
      queryClient.setQueryData(runQueryKeys.detail(updatedRun.id), updatedRun)
      queryClient.invalidateQueries({ queryKey: runQueryKeys.all() })
      queryClient.invalidateQueries({ queryKey: runQueryKeys.legs(updatedRun.id) })
      queryClient.invalidateQueries({ queryKey: runQueryKeys.reconciliation(updatedRun.id) })
    },
  })
}
