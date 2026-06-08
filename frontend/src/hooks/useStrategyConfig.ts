/**
 * React Query hooks for strategy configuration.
 *
 * Query key convention:
 *   ['strategies', strategyType, 'config'] → effective config
 */

import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  getStrategyConfig,
  updateStrategyConfig,
} from '@/services/strategyConfigService'
import type { PhaseSpreadConfigRequest, StrategyType } from '@/types'

export const strategyConfigQueryKeys = {
  config: (strategyType: StrategyType) =>
    ['strategies', strategyType, 'config'] as const,
} as const

/** Fetch effective strategy config for the logged-in user. */
export function useStrategyConfig(strategyType: StrategyType) {
  return useQuery({
    queryKey: strategyConfigQueryKeys.config(strategyType),
    queryFn: () => getStrategyConfig(strategyType),
    staleTime: 60_000,
  })
}

/** Persist a user strategy config override. */
export function useUpdateStrategyConfig(strategyType: StrategyType) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (config: PhaseSpreadConfigRequest) =>
      updateStrategyConfig(strategyType, config),
    onSuccess: (updated) => {
      queryClient.setQueryData(
        strategyConfigQueryKeys.config(strategyType),
        updated,
      )
    },
  })
}
