/**
 * Strategy configuration service — maps /v1/strategies/{strategyType}/config.
 *
 * GET  → effective config (user override or platform default)
 * PUT  → persist user override
 */

import apiClient from './apiClient'
import type { PhaseSpreadConfig, PhaseSpreadConfigRequest, StrategyType } from '@/types'

/** Fetch the effective strategy config for the authenticated user. */
export async function getStrategyConfig(
  strategyType: StrategyType,
): Promise<PhaseSpreadConfig> {
  const { data } = await apiClient.get<PhaseSpreadConfig>(
    `/v1/strategies/${strategyType}/config`,
  )
  return data
}

/** Update the user's strategy config override. */
export async function updateStrategyConfig(
  strategyType: StrategyType,
  config: PhaseSpreadConfigRequest,
): Promise<PhaseSpreadConfig> {
  const { data } = await apiClient.put<PhaseSpreadConfig>(
    `/v1/strategies/${strategyType}/config`,
    config,
  )
  return data
}
