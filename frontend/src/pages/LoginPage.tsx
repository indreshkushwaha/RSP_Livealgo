import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Activity } from 'lucide-react'
import { useMutation } from '@tanstack/react-query'
import { Card } from '@/components/common/Card'
import { Spinner } from '@/components/common/Spinner'
import { DEMO_CREDENTIALS, login } from '@/services/authService'
import { useAuthStore } from '@/store/authStore'
import type { ApiError } from '@/types'

export default function LoginPage() {
  const navigate = useNavigate()
  const setAuth = useAuthStore((s) => s.setAuth)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  const loginMutation = useMutation({
    mutationFn: () => login({ email: email.trim(), password }),
    onSuccess: (data) => {
      setAuth(data.accessToken, {
        userId: data.userId,
        email: data.email,
        displayName: data.displayName,
      })
      navigate('/dashboard', { replace: true })
    },
  })

  const fillDemo = () => {
    setEmail(DEMO_CREDENTIALS.email)
    setPassword(DEMO_CREDENTIALS.password)
  }

  const errorMessage = loginMutation.isError
    ? ((loginMutation.error as unknown as ApiError)?.detail ?? 'Login failed')
    : null

  return (
    <div className="min-h-screen bg-slate-950 flex items-center justify-center px-4">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <div className="flex items-center justify-center gap-2 mb-2">
            <Activity className="w-6 h-6 text-brand-400" />
            <span className="text-xl font-semibold text-slate-100">
              <span className="text-brand-400">Live</span> Algo
            </span>
          </div>
          <p className="text-sm text-slate-400">Sign in to your trading account</p>
        </div>

        <Card>
          <div className="px-6 py-6 space-y-4">
            <div className="rounded-lg bg-slate-800/60 border border-slate-700 px-4 py-3 space-y-1">
              <p className="text-xs font-medium text-slate-300">Demo account</p>
              <p className="text-xs text-slate-500">
                Email: <code className="text-brand-400">{DEMO_CREDENTIALS.email}</code>
              </p>
              <p className="text-xs text-slate-500">
                Password: <code className="text-brand-400">{DEMO_CREDENTIALS.password}</code>
              </p>
              <button
                type="button"
                onClick={fillDemo}
                className="text-xs text-brand-400 hover:text-brand-300 mt-1"
              >
                Use demo credentials
              </button>
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs text-slate-400" htmlFor="email">Email</label>
              <input
                id="email"
                type="email"
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="w-full px-3 py-2 text-sm bg-slate-800 border border-slate-700 rounded-lg text-slate-100 placeholder-slate-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500"
                placeholder="you@example.com"
              />
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs text-slate-400" htmlFor="password">Password</label>
              <input
                id="password"
                type="password"
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && loginMutation.mutate()}
                className="w-full px-3 py-2 text-sm bg-slate-800 border border-slate-700 rounded-lg text-slate-100 placeholder-slate-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500"
                placeholder="••••••••"
              />
            </div>

            {errorMessage && (
              <p className="text-xs text-red-400">{errorMessage}</p>
            )}

            <button
              onClick={() => loginMutation.mutate()}
              disabled={!email.trim() || !password || loginMutation.isPending}
              className="w-full flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm font-medium transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
            >
              {loginMutation.isPending && <Spinner size="sm" />}
              {loginMutation.isPending ? 'Signing in…' : 'Sign in'}
            </button>

            <p className="text-center text-xs text-slate-500">
              No account?{' '}
              <Link to="/signup" className="text-brand-400 hover:text-brand-300">
                Sign up
              </Link>
            </p>
          </div>
        </Card>
      </div>
    </div>
  )
}
