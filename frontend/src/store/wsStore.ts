/**
 * WebSocket store — manages STOMP connection and live snapshot data.
 */

import { create } from 'zustand'
import { Client, type IMessage } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import env from '@/config/env'
import type { DashboardSnapshot, RunSnapshot } from '@/types'

export type WsConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'error'

interface WsState {
  status: WsConnectionStatus
  lastError: string | null
  connectedAt: string | null
  dashboardSnapshot: DashboardSnapshot | null
  runSnapshots: Map<string, RunSnapshot>
  connect: () => void
  disconnect: () => void
  setStatus: (status: WsConnectionStatus, error?: string) => void
  setDashboardSnapshot: (snapshot: DashboardSnapshot) => void
  setRunSnapshot: (runId: string, snapshot: RunSnapshot) => void
}

let stompClient: Client | null = null

function parseDashboardSnapshot(body: string): DashboardSnapshot {
  return JSON.parse(body) as DashboardSnapshot
}

export const useWsStore = create<WsState>((set, get) => ({
  status: 'disconnected',
  lastError: null,
  connectedAt: null,
  dashboardSnapshot: null,
  runSnapshots: new Map(),

  connect: () => {
    const currentStatus = get().status
    if (currentStatus === 'connected' || currentStatus === 'connecting') {
      return
    }

    if (stompClient?.active) {
      stompClient.deactivate()
    }

    set({ status: 'connecting', lastError: null })

    const client = new Client({
      webSocketFactory: () => new SockJS(env.wsUrl),
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        set({
          status: 'connected',
          lastError: null,
          connectedAt: new Date().toISOString(),
        })

        client.subscribe('/topic/dashboard', (message: IMessage) => {
          try {
            const snapshot = parseDashboardSnapshot(message.body)
            const updatedRunSnapshots = new Map(get().runSnapshots)
            snapshot.runs?.forEach((run) => updatedRunSnapshots.set(run.runId, run))
            set({ dashboardSnapshot: snapshot, runSnapshots: updatedRunSnapshots })
          } catch {
            set({ status: 'error', lastError: 'Failed to parse dashboard snapshot' })
          }
        })
      },
      onStompError: (frame) => {
        set({
          status: 'error',
          lastError: frame.headers['message'] ?? 'STOMP error',
        })
      },
      onWebSocketClose: () => {
        if (get().status !== 'disconnected') {
          set({ status: 'connecting' })
        }
      },
      onWebSocketError: () => {
        set({ status: 'error', lastError: 'WebSocket connection failed' })
      },
    })

    stompClient = client
    client.activate()
  },

  disconnect: () => {
    if (stompClient) {
      stompClient.deactivate()
      stompClient = null
    }
    set({
      status: 'disconnected',
      connectedAt: null,
      dashboardSnapshot: null,
      runSnapshots: new Map(),
    })
  },

  setStatus: (status, error) =>
    set({
      status,
      lastError: error ?? null,
      connectedAt: status === 'connected' ? new Date().toISOString() : null,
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

export const useWsStatus = () => useWsStore((s) => s.status)

export const useDashboardSnapshot = () => useWsStore((s) => s.dashboardSnapshot)

export const useIndexQuotes = () =>
  useWsStore((s) => s.dashboardSnapshot?.indices ?? [])

export const useRunSnapshot = (runId: string) =>
  useWsStore((s) => s.runSnapshots.get(runId) ?? null)
