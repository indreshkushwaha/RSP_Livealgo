import apiClient from './apiClient'
import type { NearestExpiryResponse } from '@/types'

/** Fetch the nearest upcoming SENSEX expiry from the broker instrument master. */
export async function getNearestSensexExpiry(): Promise<NearestExpiryResponse> {
  const { data } = await apiClient.get<NearestExpiryResponse>(
    '/v1/market-data/sensex/nearest-expiry',
  )
  return data
}
