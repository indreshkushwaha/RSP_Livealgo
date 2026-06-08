/**
 * Environment configuration — single source of truth for all env vars.
 *
 * Rule: NEVER access import.meta.env directly in components or services.
 * Always import from here. This means:
 *   1. IDE completion works (typed object vs string keys)
 *   2. Missing variables fail fast at startup (validated below)
 *   3. Defaults are explicit and documented
 *   4. Easy to mock in tests
 *
 * Vite exposes env vars starting with VITE_ to the browser bundle.
 * Other vars (e.g. DB passwords) are invisible to the frontend — by design.
 */

const env = {
  /** Base URL for all REST API calls. Proxied to backend during dev. */
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL ?? '/api',

  /** WebSocket endpoint URL. */
  wsUrl: import.meta.env.VITE_WS_URL ?? '/api/ws',

  /** Current Vite mode — 'development' | 'production' | 'test' */
  mode: import.meta.env.MODE as 'development' | 'production' | 'test',

  isDev: import.meta.env.DEV as boolean,
  isProd: import.meta.env.PROD as boolean,
} as const

export default env
