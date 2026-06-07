/**
 * UI store — client-side UI state that does NOT come from the server.
 *
 * Kept separate from wsStore (server state) and React Query (server state)
 * to follow the single responsibility principle.
 *
 * Contains:
 *   - selectedRunId: which run is currently being viewed in detail
 *   - sidebarOpen: whether the mobile sidebar/drawer is open
 *   - confirmDialog: global confirmation dialog state (for square-off confirm)
 */

import { create } from 'zustand'

interface ConfirmDialog {
  title: string
  message: string
  confirmLabel: string
  variant: 'danger' | 'warning' | 'default'
  onConfirm: () => void
}

interface UiState {
  // Selected run (for detail page or highlighted row)
  selectedRunId: string | null
  setSelectedRunId: (id: string | null) => void

  // Mobile sidebar
  sidebarOpen: boolean
  setSidebarOpen: (open: boolean) => void
  toggleSidebar: () => void

  // Global confirm dialog (e.g., "Are you sure you want to square off?")
  confirmDialog: ConfirmDialog | null
  openConfirmDialog: (dialog: ConfirmDialog) => void
  closeConfirmDialog: () => void
}

export const useUiStore = create<UiState>((set) => ({
  selectedRunId: null,
  setSelectedRunId: (id) => set({ selectedRunId: id }),

  sidebarOpen: false,
  setSidebarOpen: (open) => set({ sidebarOpen: open }),
  toggleSidebar: () => set((state) => ({ sidebarOpen: !state.sidebarOpen })),

  confirmDialog: null,
  openConfirmDialog: (dialog) => set({ confirmDialog: dialog }),
  closeConfirmDialog: () => set({ confirmDialog: null }),
}))
