/**
 * Axios API client — single configured instance for all HTTP calls.
 *
 * Why a shared instance instead of plain fetch?
 *   1. Base URL configured once — no URL duplication across services
 *   2. Request interceptor adds auth headers (Phase 22) without touching services
 *   3. Response interceptor normalises errors to ApiError shape
 *   4. Timeout configured globally — prevents hanging requests during broker outage
 *
 * Error normalisation:
 *   The backend returns RFC 7807 ProblemDetail for all errors.
 *   The response interceptor maps Axios errors to a typed ApiError object
 *   so the rest of the app never handles raw Axios error shapes.
 */

import axios, { type AxiosError } from 'axios'
import type { ApiError } from '@/types'
import env from '@/config/env'
import { getAccessToken, useAuthStore } from '@/store/authStore'

export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15_000,  // 15s — enough for slow broker API calls
  headers: {
    'Content-Type': 'application/json',
    'Accept': 'application/json',
  },
})

// ── Request interceptor ─────────────────────────────────────────────────
apiClient.interceptors.request.use(
  (config) => {
    const token = getAccessToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error),
)

// ── Response interceptor ────────────────────────────────────────────────
apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiError>) => {
    if (error.response?.status === 401) {
      const publicPaths = ['/login', '/signup', '/oauth/callback']
      if (!publicPaths.includes(window.location.pathname)) {
        useAuthStore.getState().clearAuth()
        window.location.href = '/login'
      }
    }

    // Network error — no response at all
    if (!error.response) {
      const networkError: ApiError = {
        type: 'network-error',
        title: 'Network Error',
        status: 0,
        detail: 'Could not reach the backend. Check your connection.',
        timestamp: new Date().toISOString(),
      }
      return Promise.reject(networkError)
    }

    // Backend returned an RFC 7807 ProblemDetail response
    const problemDetail = error.response.data
    if (problemDetail?.status) {
      return Promise.reject(problemDetail)
    }

    // Unexpected error shape — normalise it
    const fallback: ApiError = {
      type: 'unknown-error',
      title: `HTTP ${error.response.status}`,
      status: error.response.status,
      detail: error.message,
      timestamp: new Date().toISOString(),
    }
    return Promise.reject(fallback)
  },
)

export default apiClient
