import { useState, useEffect } from 'react'
import { useLocation } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { ExternalLink, CheckCircle2, XCircle, RefreshCw, Wifi, WifiOff, Copy, Check } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { Spinner } from '@/components/common/Spinner'
import {
  connectBroker,
  getBrokerCredentials,
  getBrokerSessionStatus,
  oauthCallbackUrl,
  prepareOAuthConnect,
  saveBrokerCredentials,
} from '@/services/brokerService'
import { getServerIp } from '@/services/systemService'
import { useWsStore, useWsStatus } from '@/store/wsStore'
import { StrategyDefaultsSection } from '@/components/strategy/StrategyDefaultsSection'
import { formatDateTime } from '@/utils/format'
import type { BrokerSessionStatus } from '@/types'

/**
 * Settings page — broker session management and connection controls.
 */
export default function SettingsPage() {
  const location = useLocation()
  const queryClient = useQueryClient()
  const justConnected = (location.state as { brokerConnected?: boolean } | null)?.brokerConnected

  useEffect(() => {
    if (justConnected) {
      queryClient.invalidateQueries({ queryKey: ['brokerSession'] })
    }
  }, [justConnected, queryClient])

  return (
    <div className="space-y-6 max-w-2xl">
      <div>
        <h1 className="text-lg sm:text-xl font-semibold text-slate-100">Settings</h1>
        <p className="text-xs sm:text-sm text-slate-400 mt-0.5">
          Manage broker connection and application preferences.
        </p>
      </div>

      {justConnected && (
        <div className="flex items-center gap-2 px-4 py-3 rounded-lg bg-green-950/50 border border-green-800/50">
          <CheckCircle2 className="w-4 h-4 text-green-400 flex-shrink-0" />
          <p className="text-sm text-green-300">Successfully connected to Zerodha.</p>
        </div>
      )}

      <BrokerSessionSection />
      <StrategyDefaultsSection />
      <WebSocketSection />
      <AboutSection />
    </div>
  )
}

// ── Broker Session ──────────────────────────────────────────────────────────

function BrokerSessionSection() {
  const queryClient = useQueryClient()
  const [apiKey, setApiKey] = useState('')
  const [apiSecret, setApiSecret] = useState('')
  const [showSetupForm, setShowSetupForm] = useState(false)
  const [copied, setCopied] = useState(false)
  const [credentialsSaved, setCredentialsSaved] = useState(false)
  const [connectError, setConnectError] = useState<string | null>(null)

  const { data: session, isLoading, isError, refetch } = useQuery<BrokerSessionStatus>({
    queryKey: ['brokerSession'],
    queryFn: () => getBrokerSessionStatus(),
    retry: false,
    staleTime: 30_000,
  })

  const { data: savedCredentials } = useQuery({
    queryKey: ['brokerCredentials'],
    queryFn: () => getBrokerCredentials(),
    retry: false,
    staleTime: 60_000,
  })

  const applySavedCredentials = () => {
    if (savedCredentials) {
      setApiKey(savedCredentials.apiKey)
      setApiSecret(savedCredentials.apiSecret)
      setCredentialsSaved(true)
    }
  }

  useEffect(() => {
    if (savedCredentials) {
      setApiKey(savedCredentials.apiKey)
      setApiSecret(savedCredentials.apiSecret)
      setCredentialsSaved(true)
    }
  }, [savedCredentials])

  const openSetupForm = () => {
    applySavedCredentials()
    setShowSetupForm(true)
    setConnectError(null)
  }

  const closeSetupForm = () => {
    setShowSetupForm(false)
    setConnectError(null)
    applySavedCredentials()
  }

  const saveCredentialsMutation = useMutation({
    mutationFn: () =>
      saveBrokerCredentials({ apiKey: apiKey.trim(), apiSecret: apiSecret.trim() }),
    onSuccess: () => {
      setCredentialsSaved(true)
      setConnectError(null)
      queryClient.invalidateQueries({ queryKey: ['brokerCredentials'] })
    },
  })

  const connectMutation = useMutation({
    mutationFn: async () => {
      prepareOAuthConnect()
      return connectBroker()
    },
    onSuccess: ({ loginUrl }) => {
      setConnectError(null)
      window.open(loginUrl, '_blank', 'noopener,noreferrer')
    },
    onError: (err: { detail?: string }) => {
      setConnectError(err.detail ?? 'Failed to generate login URL. Save credentials first.')
    },
  })

  const handleCopyCallbackUrl = () => {
    navigator.clipboard.writeText(oauthCallbackUrl())
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }

  const isConnected = session?.connected === true
  const isExpired =
    session?.expiryTime != null && new Date(session.expiryTime) < new Date()

  return (
    <Card>
      <div className="px-4 py-4 sm:px-6 sm:py-5">
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-sm font-semibold text-slate-100 uppercase tracking-wide">
            Broker Connection
          </h2>
          <button
            onClick={() => refetch()}
            className="p-1.5 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors"
            aria-label="Refresh session"
          >
            <RefreshCw className={`w-4 h-4 ${isLoading ? 'animate-spin' : ''}`} />
          </button>
        </div>

        {isLoading ? (
          <div className="flex items-center gap-3 py-2">
            <Spinner />
            <span className="text-sm text-slate-400">Checking broker session…</span>
          </div>
        ) : isError ? (
          <p className="text-sm text-red-400">Failed to check session. Is the backend running?</p>
        ) : isConnected && !isExpired ? (
          <ActiveSessionCard session={session!} onReconnect={openSetupForm} />
        ) : (
          <div className="flex items-center gap-3 py-2">
            <XCircle className="w-5 h-5 text-slate-500 flex-shrink-0" />
            <div>
              <p className="text-sm font-medium text-slate-300">
                {isExpired ? 'Session expired' : 'Not connected to Zerodha'}
              </p>
              <p className="text-xs text-slate-500 mt-0.5">
                Save your API credentials and connect to enable live trading.
              </p>
            </div>
            <button
              onClick={openSetupForm}
              className="ml-auto px-3 py-1.5 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-xs font-medium transition-colors flex-shrink-0"
            >
              Connect
            </button>
          </div>
        )}

        {!showSetupForm && <ServerIpWhitelistBlock />}

        {showSetupForm && (
          <div className="mt-4 pt-4 border-t border-slate-800 space-y-4">
            <h3 className="text-xs font-medium text-slate-300 uppercase tracking-wide">
              Zerodha Kite Setup
            </h3>

            {/* Step 1 — Credentials */}
            <div className="space-y-3">
              <p className="text-xs text-slate-400">Step 1 · Save your Kite API credentials</p>
              <div className="space-y-1.5">
                <label className="block text-xs text-slate-500" htmlFor="apiKey">
                  API Key
                </label>
                <input
                  id="apiKey"
                  type="text"
                  value={apiKey}
                  onChange={(e) => { setApiKey(e.target.value); setCredentialsSaved(false) }}
                  placeholder="e.g. a1b2c3d4e5f6g7h8"
                  className="w-full px-3 py-2 text-sm bg-slate-800 border border-slate-700 rounded-lg text-slate-100 placeholder-slate-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500 font-mono"
                />
              </div>
              <div className="space-y-1.5">
                <label className="block text-xs text-slate-500" htmlFor="apiSecret">
                  API Secret
                </label>
                <input
                  id="apiSecret"
                  type="password"
                  value={apiSecret}
                  onChange={(e) => { setApiSecret(e.target.value); setCredentialsSaved(false) }}
                  placeholder="Your Kite API secret"
                  className="w-full px-3 py-2 text-sm bg-slate-800 border border-slate-700 rounded-lg text-slate-100 placeholder-slate-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500 font-mono"
                />
              </div>
              <button
                onClick={() => saveCredentialsMutation.mutate()}
                disabled={!apiKey.trim() || !apiSecret.trim() || saveCredentialsMutation.isPending}
                className="px-4 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-sm font-medium transition-colors disabled:opacity-40 disabled:cursor-not-allowed flex items-center gap-2"
              >
                {saveCredentialsMutation.isPending && <Spinner />}
                {saveCredentialsMutation.isPending ? 'Saving…' : 'Save Credentials'}
              </button>
              {saveCredentialsMutation.isError && (
                <p className="text-xs text-red-400">Failed to save credentials. Check your values and try again.</p>
              )}
              {credentialsSaved && (
                <p className="text-xs text-green-400 flex items-center gap-1">
                  <Check className="w-3 h-3" /> Credentials saved.
                </p>
              )}
            </div>

            {/* Step 2 — Redirect URL */}
            <div className="space-y-1.5">
              <p className="text-xs text-slate-400">
                Step 2 · Whitelist this server IP in your{' '}
                <a
                  href="https://developers.kite.trade/"
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-brand-400 hover:text-brand-300"
                >
                  Kite developer app
                </a>
                {' '}(App settings → IP whitelist)
              </p>
              <ServerIpWhitelistBlock compact />
            </div>

            {/* Step 3 — Redirect URL */}
            <div className="space-y-1.5">
              <p className="text-xs text-slate-400">
                Step 3 · Set this redirect URL in your Kite developer app
              </p>
              <p className="text-xs text-slate-500 mt-1">
                Must match exactly — use the same host you open this app with (e.g.{' '}
                <code className="text-slate-400">localhost</code>, not{' '}
                <code className="text-slate-400">127.0.0.1</code>).
              </p>
              <div className="flex items-center gap-2 px-3 py-2 bg-slate-800/50 rounded-lg">
                <code className="text-xs text-slate-400 font-mono truncate flex-1">
                  {oauthCallbackUrl()}
                </code>
                <button
                  onClick={handleCopyCallbackUrl}
                  className="flex items-center gap-1 text-xs text-brand-400 hover:text-brand-300 transition-colors flex-shrink-0"
                >
                  {copied ? <Check className="w-3 h-3" /> : <Copy className="w-3 h-3" />}
                  {copied ? 'Copied' : 'Copy'}
                </button>
              </div>
            </div>

            {/* Step 4 — Connect */}
            <div className="space-y-1.5">
              <p className="text-xs text-slate-400">
                Step 4 · Open Zerodha login — you will be redirected back here automatically.
              </p>
              {connectError && (
                <p className="text-xs text-red-400">{connectError}</p>
              )}
              <div className="flex items-center gap-2 pt-1">
                <button
                  onClick={() => connectMutation.mutate(undefined)}
                  disabled={connectMutation.isPending}
                  className="flex items-center gap-2 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm font-medium transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
                >
                  {connectMutation.isPending ? <Spinner /> : <ExternalLink className="w-4 h-4" />}
                  {connectMutation.isPending ? 'Opening…' : 'Connect Zerodha'}
                </button>
                <button
                  onClick={closeSetupForm}
                  className="px-4 py-2 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-slate-800 text-sm transition-colors"
                >
                  Cancel
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    </Card>
  )
}

function ServerIpWhitelistBlock({ compact = false }: { compact?: boolean }) {
  const [copied, setCopied] = useState(false)

  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ['serverIp'],
    queryFn: getServerIp,
    staleTime: 5 * 60_000,
    retry: 1,
  })

  const displayIp = data?.publicIp ?? data?.localIps?.[0] ?? null

  const handleCopy = () => {
    if (!displayIp) return
    navigator.clipboard.writeText(displayIp)
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }

  return (
    <div className={compact ? 'space-y-1.5' : 'mt-4 pt-4 border-t border-slate-800 space-y-2'}>
      {!compact && (
        <div className="flex items-center justify-between">
          <p className="text-xs font-medium text-slate-400 uppercase tracking-wide">
            Server IP (Kite whitelist)
          </p>
          <button
            onClick={() => refetch()}
            className="p-1 rounded text-slate-500 hover:text-slate-300 transition-colors"
            aria-label="Refresh server IP"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${isLoading ? 'animate-spin' : ''}`} />
          </button>
        </div>
      )}
      {!compact && (
        <p className="text-xs text-slate-500">
          Add this IP in your Kite app settings under IP whitelist. Zerodha sees this address when
          this server calls the Kite API.
        </p>
      )}
      {isLoading ? (
        <div className="flex items-center gap-2 py-1">
          <Spinner />
          <span className="text-xs text-slate-500">Detecting server IP…</span>
        </div>
      ) : isError || !displayIp ? (
        <p className="text-xs text-slate-500">
          Could not detect public IP.
          {data?.localIps?.length
            ? ` Local: ${data.localIps.join(', ')}`
            : ' Check your network or try refresh.'}
        </p>
      ) : (
        <>
          <div className="flex items-center gap-2 px-3 py-2 bg-slate-800/50 rounded-lg">
            <code className="text-xs text-slate-200 font-mono flex-1">{displayIp}</code>
            {data?.publicIp == null && (
              <span className="text-[10px] text-yellow-500/80 flex-shrink-0">local</span>
            )}
            <button
              onClick={handleCopy}
              className="flex items-center gap-1 text-xs text-brand-400 hover:text-brand-300 transition-colors flex-shrink-0"
            >
              {copied ? <Check className="w-3 h-3" /> : <Copy className="w-3 h-3" />}
              {copied ? 'Copied' : 'Copy'}
            </button>
          </div>
          {!compact && data?.localIps?.length ? (
            <p className="text-[11px] text-slate-600 font-mono">
              Local: {data.localIps.join(', ')}
            </p>
          ) : null}
        </>
      )}
    </div>
  )
}

function ActiveSessionCard({
  session,
  onReconnect,
}: {
  session: BrokerSessionStatus
  onReconnect: () => void
}) {
  const isExpired =
    session.expiryTime != null && new Date(session.expiryTime) < new Date()

  return (
    <div className="space-y-3">
      <div className="flex items-start gap-3">
        {isExpired ? (
          <XCircle className="w-5 h-5 text-yellow-500 flex-shrink-0 mt-0.5" />
        ) : (
          <CheckCircle2 className="w-5 h-5 text-green-400 flex-shrink-0 mt-0.5" />
        )}
        <div className="flex-1 min-w-0">
          <p className="text-sm font-medium text-slate-100">
            {session.brokerAccountId ?? 'Zerodha Account'}
          </p>
          <p className="text-xs text-slate-500 mt-0.5">
            {isExpired
              ? 'Session expired — please reconnect'
              : session.expiryTime
              ? `Connected · expires ${formatDateTime(session.expiryTime)}`
              : 'Connected to Zerodha'}
          </p>
        </div>
        <button
          onClick={onReconnect}
          className="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-medium transition-colors flex-shrink-0"
        >
          Reconnect
        </button>
      </div>

      <div className="grid grid-cols-2 gap-3 pt-1">
        <div className="bg-slate-800/50 rounded-lg px-3 py-2">
          <p className="text-xs text-slate-500">Broker</p>
          <p className="text-sm font-medium text-slate-200 mt-0.5">ZERODHA</p>
        </div>
        <div className="bg-slate-800/50 rounded-lg px-3 py-2">
          <p className="text-xs text-slate-500">Account ID</p>
          <p className="text-xs font-mono text-slate-400 mt-0.5 truncate">
            {session.brokerAccountId ?? '—'}
          </p>
        </div>
      </div>
    </div>
  )
}

// ── WebSocket ───────────────────────────────────────────────────────────────

function WebSocketSection() {
  const wsStatus = useWsStatus()
  const { connect, disconnect } = useWsStore()

  const statusConfig = {
    connected:    { icon: <Wifi className="w-5 h-5 text-green-400" />,       label: 'Connected',   dot: 'bg-green-400',                  text: 'text-green-400'  },
    connecting:   { icon: <Wifi className="w-5 h-5 text-yellow-400" />,      label: 'Connecting…', dot: 'bg-yellow-400 animate-pulse',    text: 'text-yellow-400' },
    error:        { icon: <WifiOff className="w-5 h-5 text-red-400" />,      label: 'Error',       dot: 'bg-red-400',                    text: 'text-red-400'    },
    disconnected: { icon: <WifiOff className="w-5 h-5 text-slate-500" />,    label: 'Offline',     dot: 'bg-slate-500',                  text: 'text-slate-400'  },
  } as const

  const cfg = statusConfig[wsStatus]

  return (
    <Card>
      <div className="px-4 py-4 sm:px-6 sm:py-5">
        <h2 className="text-sm font-semibold text-slate-100 uppercase tracking-wide mb-4">
          Live Data (WebSocket)
        </h2>

        <div className="flex items-center gap-3">
          {cfg.icon}
          <div className="flex-1">
            <p className={`text-sm font-medium ${cfg.text}`}>{cfg.label}</p>
            <p className="text-xs text-slate-500 mt-0.5">
              {wsStatus === 'connected'
                ? 'Receiving live P&L and tick data every 500 ms.'
                : wsStatus === 'connecting'
                ? 'Establishing STOMP connection…'
                : wsStatus === 'error'
                ? 'Connection failed. Check backend logs.'
                : 'Not connected. Click Connect to start receiving live data.'}
            </p>
          </div>

          {wsStatus === 'connected' || wsStatus === 'connecting' ? (
            <button
              onClick={disconnect}
              className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-medium transition-colors flex-shrink-0"
            >
              Disconnect
            </button>
          ) : (
            <button
              onClick={connect}
              className="px-3 py-1.5 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-xs font-medium transition-colors flex-shrink-0"
            >
              Connect
            </button>
          )}
        </div>

        {wsStatus === 'error' && (
          <button
            onClick={connect}
            className="mt-3 text-xs text-brand-400 hover:text-brand-300 transition-colors"
          >
            Retry connection
          </button>
        )}
      </div>
    </Card>
  )
}

// ── About ───────────────────────────────────────────────────────────────────

function AboutSection() {
  return (
    <Card>
      <div className="px-4 py-4 sm:px-6 sm:py-5">
        <h2 className="text-sm font-semibold text-slate-100 uppercase tracking-wide mb-4">
          About
        </h2>
        <dl className="space-y-2 text-sm">
          {[
            ['Application', 'LiveAlgo Strategy'],
            ['Backend', 'Spring Boot 3.2 · Java 21'],
            ['Frontend', 'React 18 · Vite · Tailwind CSS'],
            ['Database', 'PostgreSQL 15'],
          ].map(([label, value]) => (
            <div key={label} className="flex items-center justify-between py-1 border-b border-slate-800 last:border-0">
              <dt className="text-slate-500">{label}</dt>
              <dd className="text-slate-300 font-mono text-xs">{value}</dd>
            </div>
          ))}
        </dl>
      </div>
    </Card>
  )
}
