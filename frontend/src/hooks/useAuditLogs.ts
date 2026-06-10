/**
 * React Query hook for the global audit log (admin logs page).
 *
 * Query key convention:
 *   ['audit', 'list', params]  → paginated global log
 */

import { useQuery } from '@tanstack/react-query'
import apiClient from '@/services/apiClient'
import type { AuditEvent, PageResponse } from '@/types'

// ── Service ──────────────────────────────────────────────────────────────

export interface ListAuditParams {
  page?:     number | undefined
  size?:     number | undefined
  severity?: string | undefined   // DEBUG | INFO | WARN | ERROR | CRITICAL | '' (all)
  search?:   string | undefined
}

export async function listAuditEvents(params?: ListAuditParams): Promise<PageResponse<AuditEvent>> {
  const cleanParams: Record<string, string | number> = {
    page: params?.page ?? 0,
    size: params?.size ?? 50,
  }
  if (params?.severity) cleanParams.severity = params.severity
  if (params?.search)   cleanParams.search   = params.search

  const { data } = await apiClient.get<PageResponse<AuditEvent>>('/v1/audit', { params: cleanParams })
  return data
}

// ── Hook ─────────────────────────────────────────────────────────────────

export const auditQueryKeys = {
  list: (params?: ListAuditParams) => ['audit', 'list', params] as const,
}

/**
 * Fetch the paginated global audit log.
 * Auto-refetches every 15 s so the logs page stays fresh without a manual refresh.
 */
export function useAuditLogs(params?: ListAuditParams) {
  return useQuery({
    queryKey: auditQueryKeys.list(params),
    queryFn:  () => listAuditEvents(params),
    staleTime: 15_000,
    refetchInterval: 15_000,
  })
}
