/**
 * Broker service — API calls for per-user Zerodha credential and session management.
 */

import apiClient from './apiClient'
import { getUserId } from '@/store/authStore'
import type { BrokerCredentials, BrokerSessionStatus } from '@/types'

export interface SaveCredentialsPayload {
  apiKey: string
  apiSecret: string
}

export interface BrokerLoginUrlResponse {
  loginUrl: string
}

/** sessionStorage key set in Settings before opening Kite login. */
export const KITE_OAUTH_USER_ID_KEY = 'kite_oauth_user_id'

/** Persist the user's Zerodha API key and secret. */
export async function saveBrokerCredentials(payload: SaveCredentialsPayload): Promise<void> {
  await apiClient.post('/v1/broker/credentials', {
    apiKey: payload.apiKey.trim(),
    apiSecret: payload.apiSecret.trim(),
  })
}

/** Generate the Zerodha login URL from stored credentials. */
export async function connectBroker(): Promise<BrokerLoginUrlResponse> {
  const { data } = await apiClient.post<BrokerLoginUrlResponse>('/v1/broker/connect', {})
  return data
}

/** Get current broker connection status for the logged-in user. */
export async function getBrokerSessionStatus(): Promise<BrokerSessionStatus> {
  const { data } = await apiClient.get<BrokerSessionStatus>('/v1/broker/session')
  return data
}

/** Load saved Kite API credentials for the settings form. Returns null if none saved. */
export async function getBrokerCredentials(): Promise<BrokerCredentials | null> {
  try {
    const { data } = await apiClient.get<BrokerCredentials>('/v1/broker/credentials')
    return data
  } catch (err: unknown) {
    const status = (err as { response?: { status?: number } })?.response?.status
    if (status === 404) return null
    throw err
  }
}

/** Complete OAuth after Zerodha redirect — exchange request_token for a session. */
export async function handleOAuthCallback(requestToken: string, userId: string): Promise<BrokerSessionStatus> {
  const { data } = await apiClient.get<BrokerSessionStatus>('/v1/broker/callback', {
    params: { request_token: requestToken.trim(), userId },
  })
  return data
}

/**
 * Redirect URL to register in the Zerodha Kite developer app.
 *
 * Use a fixed URL (no userId) — Kite requires an exact match. The platform user id
 * is stored in sessionStorage before opening the login page.
 */
export function oauthCallbackUrl(): string {
  return `${window.location.origin}/oauth/callback`
}

/** Call before opening the Kite login window so the callback knows which tenant to use. */
export function prepareOAuthConnect(): void {
  const userId = getUserId()
  if (!userId) {
    throw new Error('You must be logged in before connecting Zerodha.')
  }
  sessionStorage.setItem(KITE_OAUTH_USER_ID_KEY, userId)
}
