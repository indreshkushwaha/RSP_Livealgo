import { create } from 'zustand'
import { persist } from 'zustand/middleware'

export interface AuthUser {
  userId: string
  email: string
  displayName: string
}

interface AuthState {
  accessToken: string | null
  user: AuthUser | null

  setAuth: (accessToken: string, user: AuthUser) => void
  clearAuth: () => void
  isAuthenticated: () => boolean
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set, get) => ({
      accessToken: null,
      user: null,

      setAuth: (accessToken, user) => set({ accessToken, user }),

      clearAuth: () => set({ accessToken: null, user: null }),

      isAuthenticated: () => !!get().accessToken,
    }),
    { name: 'livealgo-auth' },
  ),
)

/** Read token outside React (e.g. axios interceptors). */
export function getAccessToken(): string | null {
  return useAuthStore.getState().accessToken
}

export function getUserId(): string | null {
  return useAuthStore.getState().user?.userId ?? null
}
