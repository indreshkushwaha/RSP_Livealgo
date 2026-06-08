import apiClient from './apiClient'
import type { AuthResponse } from '@/types'

export interface SignupPayload {
  email: string
  password: string
  displayName: string
}

export interface LoginPayload {
  email: string
  password: string
}

export async function signup(payload: SignupPayload): Promise<AuthResponse> {
  const { data } = await apiClient.post<AuthResponse>('/v1/auth/signup', payload)
  return data
}

export async function login(payload: LoginPayload): Promise<AuthResponse> {
  const { data } = await apiClient.post<AuthResponse>('/v1/auth/login', payload)
  return data
}

/** Demo account seeded on backend startup. */
export const DEMO_CREDENTIALS = {
  email: 'demo@livealgo.com',
  password: 'demo123456',
  displayName: 'Demo User',
} as const
