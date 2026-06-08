import { useEffect } from 'react'
import { useWsStore } from '@/store/wsStore'

/**
 * Opens the STOMP connection when the authenticated layout mounts.
 */
export function useWebSocketConnection() {
  const connect = useWsStore((s) => s.connect)
  const disconnect = useWsStore((s) => s.disconnect)

  useEffect(() => {
    connect()
    return () => disconnect()
  }, [connect, disconnect])
}
