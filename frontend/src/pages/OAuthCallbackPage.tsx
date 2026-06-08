import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { CheckCircle2, XCircle } from 'lucide-react'
import { Spinner } from '@/components/common/Spinner'
import {
  getBrokerSessionStatus,
  handleOAuthCallback,
  KITE_OAUTH_USER_ID_KEY,
} from '@/services/brokerService'
import { getUserId } from '@/store/authStore'
import type { ApiError } from '@/types'

function oauthProcessedKey(requestToken: string) {
  return `kite_oauth_done_${requestToken}`
}

function oauthProcessingKey(requestToken: string) {
  return `kite_oauth_processing_${requestToken}`
}

/**
 * OAuth callback — exchange Zerodha request_token exactly once.
 *
 * Do NOT use a cleanup `cancelled` flag: React StrictMode runs cleanup before the
 * async response returns, which silently drops success and leaves the UI stuck.
 */
export default function OAuthCallbackPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(null)
  const [done, setDone] = useState(false)

  useEffect(() => {
    const status = searchParams.get('status')
    if (status && status !== 'success') {
      setError('Zerodha login was not completed. Please try again from Settings.')
      return
    }

    const requestToken = searchParams.get('request_token')?.trim()
    if (!requestToken) {
      setError('Missing request_token in the callback URL.')
      return
    }

    const processedKey = oauthProcessedKey(requestToken)
    const processingKey = oauthProcessingKey(requestToken)

    if (sessionStorage.getItem(processedKey) === 'done') {
      setDone(true)
      navigate('/settings', { replace: true, state: { brokerConnected: true } })
      return
    }

    // Another effect invocation (StrictMode) is already exchanging this token
    const processingStarted = sessionStorage.getItem(processingKey)
    if (processingStarted) {
      const ageMs = Date.now() - Number(processingStarted)
      if (!Number.isNaN(ageMs) && ageMs < 30_000) {
        return
      }
      sessionStorage.removeItem(processingKey)
    }

    const userId =
      sessionStorage.getItem(KITE_OAUTH_USER_ID_KEY) ??
      searchParams.get('userId') ??
      getUserId()

    if (!userId) {
      setError('Could not determine user identity. Open Settings and click Connect Zerodha again.')
      return
    }

    sessionStorage.setItem(processingKey, String(Date.now()))

    const finishSuccess = () => {
      sessionStorage.setItem(processedKey, 'done')
      sessionStorage.removeItem(processingKey)
      sessionStorage.removeItem(KITE_OAUTH_USER_ID_KEY)
      setDone(true)
      setTimeout(() => {
        navigate('/settings', { replace: true, state: { brokerConnected: true } })
      }, 800)
    }

    handleOAuthCallback(requestToken, userId)
      .then(finishSuccess)
      .catch(async (err: ApiError) => {
        sessionStorage.removeItem(processingKey)

        const detail = err.detail ?? 'Failed to complete Zerodha login.'

        // Token may have been consumed by a prior attempt that didn't update UI — check session
        if (detail.toLowerCase().includes('invalid') || detail.toLowerCase().includes('expired')) {
          try {
            const session = await getBrokerSessionStatus()
            if (session.connected) {
              finishSuccess()
              return
            }
          } catch {
            // ignore — show original error below
          }
          setError(
            `${detail} The request token is single-use — go back to Settings and click Connect Zerodha again.`
          )
          return
        }

        setError(detail)
      })
  }, [searchParams, navigate])

  return (
    <div className="min-h-screen bg-slate-950 flex items-center justify-center px-4">
      <div className="max-w-md w-full text-center space-y-4">
        {error ? (
          <>
            <XCircle className="w-12 h-12 text-red-400 mx-auto" />
            <h1 className="text-lg font-semibold text-slate-100">Connection failed</h1>
            <p className="text-sm text-slate-400">{error}</p>
            <Link
              to="/settings"
              className="inline-block mt-2 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm font-medium transition-colors"
            >
              Back to Settings
            </Link>
          </>
        ) : done ? (
          <>
            <CheckCircle2 className="w-12 h-12 text-green-400 mx-auto" />
            <h1 className="text-lg font-semibold text-slate-100">Connected to Zerodha</h1>
            <p className="text-sm text-slate-400">Redirecting to Settings…</p>
          </>
        ) : (
          <>
            <Spinner className="mx-auto" />
            <h1 className="text-lg font-semibold text-slate-100">Completing Zerodha login…</h1>
            <p className="text-sm text-slate-400">Exchanging your session token with the backend.</p>
          </>
        )}
      </div>
    </div>
  )
}
