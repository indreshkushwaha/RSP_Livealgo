/**
 * WebSocket store — manages STOMP connection and live snapshot data.
 *
 * Why Zustand instead of React context?
 *   - Context re-renders ALL consumers on every update.
 *   - Snapshots arrive every 500ms. Context would re-render every component
 *     subscribed to the dashboard context 120 times per minute.
 *   - Zustand uses selector subscriptions — a component reading only
 *     `totalPnl` re-renders only when `totalPnl` changes, not on every
 *     snapshot tick.
 *
 * Connection lifecycle:
 *   connect()   → opens SockJS + STOMP connection
 *   disconnect() → closes cleanly
 *   Status: 'disconnected' | 'connecting' | 'connected' | 'error'
 *
 * Phase 20 (WebSocket Dashboard) will fill in the real STOMP subscription logic.
 * This skeleton ensures the store shape is established so components can
 * subscribe to it now and get live data later without interface changes.
 */

import { create } from 'zustand'
import type { DashboardSnapshot, RunSnapshot } from '@/types'

export type WsConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'error'

interface WsState {
  // Connection state
  status: WsConnectionStatus
  lastError: string | null
  connectedAt: string | null

  // Live snapshot data (updated every ~500ms when connected)
  dashboardSnapshot: DashboardSnapshot | null
  runSnapshots: Map<string, RunSnapshot>  // keyed by runId

  // Actions
  connect: () => void
  disconnect: () => void
  setStatus: (status: WsConnectionStatus, error?: string) => void
  setDashboardSnapshot: (snapshot: DashboardSnapshot) => void
  setRunSnapshot: (runId: string, snapshot: RunSnapshot) => void
}

export const useWsStore = create<WsState>((set) => ({
  // Initial state
  status: 'disconnected',
  lastError: null,
  connectedAt: null,
  dashboardSnapshot: null,
  runSnapshots: new Map(),

  connect: () => {
    // Phase 20: initialise Client from '@stomp/stompjs' here
    set({ status: 'connecting', lastError: null })
    // Placeholder — real connection logic in Phase 20
  },

  disconnect: () => {
    // Phase 20: client.deactivate() here
    set({ status: 'disconnected', connectedAt: null })
  },

  setStatus: (status, error) =>
    set({
      status,
      lastError: error ?? null,
      connectedAt: status === 'connected' ? new Date().toISOString() : undefined,
    }),

  setDashboardSnapshot: (snapshot) =>
    set({ dashboardSnapshot: snapshot }),

  setRunSnapshot: (runId, snapshot) =>
    set((state) => {
      const updated = new Map(state.runSnapshots)
      updated.set(runId, snapshot)
      return { runSnapshots: updated }
    }),
}))

// ── Selector hooks (prevent unnecessary re-renders) ──────────────────────

/** Connection status only — re-renders only on status changes. */
export const useWsStatus = () => useWsStore((s) => s.status)

/** Dashboard snapshot — re-renders every ~500ms when connected. */
export const useDashboardSnapshot = () => useWsStore((s) => s.dashboardSnapshot)

/** Single run snapshot — re-renders only when that run's data changes. */
export const useRunSnapshot = (runId: string) =>
  useWsStore((s) => s.runSnapshots.get(runId) ?? null)
