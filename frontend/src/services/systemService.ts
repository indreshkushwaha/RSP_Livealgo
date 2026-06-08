import apiClient from './apiClient'
import type { ServerIpInfo } from '@/types'

/** Server public/local IPs for Kite developer console whitelisting. */
export async function getServerIp(): Promise<ServerIpInfo> {
  const { data } = await apiClient.get<ServerIpInfo>('/v1/system/server-ip')
  return data
}
