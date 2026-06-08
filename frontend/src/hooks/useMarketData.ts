import { useQuery } from '@tanstack/react-query'
import { getNearestSensexExpiry } from '@/services/marketDataService'

export const marketDataQueryKeys = {
  nearestSensexExpiry: () => ['market-data', 'sensex', 'nearest-expiry'] as const,
} as const

/**
 * Fetch the nearest upcoming SENSEX expiry.
 * Enabled only when `enabled` is true (e.g. when the create-run modal is open).
 * Stale for 5 minutes — expiry dates don't change often.
 */
export function useNearestSensexExpiry(enabled = true) {
  return useQuery({
    queryKey: marketDataQueryKeys.nearestSensexExpiry(),
    queryFn: getNearestSensexExpiry,
    enabled,
    staleTime: 5 * 60_000,
  })
}
